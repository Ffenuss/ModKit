/* SPDX-License-Identifier: GPL-2.0-or-later
 * CI-only subset of the Android emulator Goldfish address space PCI ABI.
 * Fixed 2 GiB virt guest, no migration, no host descriptors or pipes.
 */
#include "qemu/osdep.h"
#include "hw/pci/pci_device.h"
#include "hw/pci/pci.h"
#include "qemu/units.h"
#include "qemu/bitmap.h"
#include "qemu/bswap.h"
#include "qapi/error.h"

#define ARENA (128 * MiB)
#define PAGE_BYTES 4096
#define PAGES (ARENA / PAGE_BYTES)
#define TYPE_GAS_PROBE "goldfish-ram-probe"
OBJECT_DECLARE_SIMPLE_TYPE(GasProbe, GAS_PROBE)

typedef struct Client {
    uint64_t ping;
    unsigned type;
    bool live;
} Client;

typedef struct Block {
    uint32_t off, bytes, owner;
} Block;

struct GasProbe {
    PCIDevice parent_obj;
    MemoryRegion control, ram;
    uint32_t r[13];
    Client clients[256];
    Block blocks[512];
    DECLARE_BITMAP(used, PAGES);
    unsigned events;
};

static uint64_t pair32(uint32_t *p)
{
    return p[0] | ((uint64_t)p[1] << 32);
}

static void release(GasProbe *s, Block *b)
{
    memset((uint8_t *)memory_region_get_ram_ptr(&s->ram) + b->off, 0, b->bytes);
    bitmap_clear(s->used, b->off / PAGE_BYTES, b->bytes / PAGE_BYTES);
    *b = (Block){0};
}

static Block *reserve_block(GasProbe *s, uint64_t size, unsigned owner)
{
    unsigned align = s->r[2], n, pos;
    if (!size || size > ARENA || (align != 4096 && align != 16384 && align != 65536)) {
        return NULL;
    }
    n = ROUND_UP(size, align) / PAGE_BYTES;
    pos = bitmap_find_next_zero_area(s->used, PAGES, 0, n, align / PAGE_BYTES - 1);
    if (pos > PAGES - n) {
        return NULL;
    }
    for (unsigned i = 0; i < ARRAY_SIZE(s->blocks); i++) {
        Block *b = &s->blocks[i];
        if (!b->bytes) {
            bitmap_set(s->used, pos, n);
            *b = (Block){pos * PAGE_BYTES, n * PAGE_BYTES, owner};
            return b;
        }
    }
    return NULL;
}

static unsigned command(GasProbe *s, uint32_t cmd)
{
    unsigned id = s->r[10];
    if (cmd == 1) {
        Block *b = reserve_block(s, pair32(&s->r[3]), 0);
        if (!b) {
            return ENOMEM;
        }
        s->r[3] = b->bytes;
        s->r[5] = b->off;
        s->r[4] = s->r[6] = 0;
        return 0;
    }
    if (cmd == 2) {
        for (unsigned i = 0; i < ARRAY_SIZE(s->blocks); i++) {
            Block *b = &s->blocks[i];
            if (b->bytes && !b->owner && pair32(&s->r[5]) == b->off) {
                release(s, b);
                return 0;
            }
        }
        return EINVAL;
    }
    if (cmd == 3) {
        for (unsigned i = 1; i < ARRAY_SIZE(s->clients); i++) {
            if (!s->clients[i].live) {
                s->clients[i] = (Client){.live = true};
                s->r[10] = i;
                return 0;
            }
        }
        s->r[10] = 0;
        return ENOMEM;
    }
    if (!id || id >= ARRAY_SIZE(s->clients) || !s->clients[id].live) {
        return EINVAL;
    }
    if (cmd == 4) {
        for (unsigned i = 0; i < ARRAY_SIZE(s->blocks); i++) {
            if (s->blocks[i].owner == id) {
                release(s, &s->blocks[i]);
            }
        }
        s->clients[id] = (Client){0};
        return 0;
    }
    if (cmd == 5) {
        uint64_t p = pair32(&s->r[8]);
        /* Only ordinary guest RAM on virt, never MMIO or host pointers. */
        if ((p & 7) || p < GiB || p > 3 * GiB - 40) {
            return EINVAL;
        }
        s->clients[id].ping = p;
        return 0;
    }
    return ENOSYS;
}

static void ping_client(GasProbe *s, uint32_t id)
{
    uint64_t msg[3], addr, size, op, result = UINT64_MAX;
    Client *c;
    if (!id || id >= ARRAY_SIZE(s->clients)) {
        return;
    }
    c = &s->clients[id];
    if (!c->live || !c->ping) {
        return;
    }
    PCIDevice *dev = PCI_DEVICE(s);
    uint16_t command_reg = pci_get_word(dev->config + PCI_COMMAND);
    MemTxResult tx = pci_dma_read(dev, c->ping, msg, sizeof(msg));
    if (tx != MEMTX_OK) {
        s->r[1] = EIO;
        if (s->events++ < 64) {
            fprintf(stderr, "GoldfishRAM DMA read failed tx=%u master=%d mem=%d\n",
                    (unsigned)tx, !!(command_reg & PCI_COMMAND_MASTER),
                    !!(command_reg & PCI_COMMAND_MEMORY));
        }
        return;
    }
    addr = le64_to_cpu(msg[0]);
    size = le64_to_cpu(msg[1]);
    op = le64_to_cpu(msg[2]);
    if (!c->type) {
        if (op == 5 || op == 6) {
            c->type = op;
            result = 0;
        }
    } else if (c->type == 6 && op == 3) {
        result = 0;
    } else if (c->type == 6 && op == 1) {
        Block *b = reserve_block(s, size, id);
        if (b) {
            msg[0] = cpu_to_le64(b->off);
            msg[1] = cpu_to_le64(b->bytes);
            result = 0;
        }
    } else if (op == 1 || op == 2) {
        uint64_t base = pci_get_bar_addr(PCI_DEVICE(s), 1);
        for (unsigned i = 0; i < ARRAY_SIZE(s->blocks); i++) {
            Block *b = &s->blocks[i];
            if (!b->bytes || base == PCI_BAR_UNMAPPED || addr != base + b->off) {
                continue;
            }
            if (c->type == 6 && b->owner == id && op == 2) {
                release(s, b);
                result = 0;
            } else if (c->type == 5 && !b->owner && size <= b->bytes) {
                /* Type 5 already has BAR-backed pages from command 1.
                 * The kernel owns their lifetime via command 2. */
                if (op == 2) {
                    memset((uint8_t *)memory_region_get_ram_ptr(&s->ram) + b->off, 0, b->bytes);
                }
                result = 0;
            }
            break;
        }
    }
    if (s->events++ < 64) {
        fprintf(stderr, "GoldfishRAM type=%u op=%" PRIu64 " ok=%d\n",
                c->type, op, result == 0);
    }
    msg[2] = cpu_to_le64(result);
    if (pci_dma_write(PCI_DEVICE(s), c->ping, msg, sizeof(msg)) != MEMTX_OK) {
        s->r[1] = EIO;
        c->ping = 0;
    }
}

static uint64_t gas_read(void *opaque, hwaddr off, unsigned size)
{
    GasProbe *s = opaque;
    return off < sizeof(s->r) ? s->r[off / 4] : 0;
}

static void gas_write(void *opaque, hwaddr off, uint64_t val, unsigned size)
{
    GasProbe *s = opaque;
    if (s->events < 8) {
        fprintf(stderr, "GoldfishRAM register=%u size=%u\n", (unsigned)off, size);
        s->events++;
    }
    if (off == 0) {
        s->r[1] = command(s, val);
        if (s->events++ < 64) {
            fprintf(stderr, "GoldfishRAM cmd=%u status=%u\n", (unsigned)val, s->r[1]);
        }
    } else if (off == 28) {
        ping_client(s, val);
    } else if (off >= 8 && off < sizeof(s->r)) {
        s->r[off / 4] = val;
    }
}

static const MemoryRegionOps gas_ops = {
    .read = gas_read, .write = gas_write, .endianness = DEVICE_LITTLE_ENDIAN,
    .valid = { .min_access_size = 4, .max_access_size = 4 },
};

static void gas_realize(PCIDevice *dev, Error **errp)
{
    GasProbe *s = GAS_PROBE(dev);
    pci_config_set_interrupt_pin(dev->config, 2);
    pci_set_byte(dev->config + PCI_INTERRUPT_LINE, 2);
    s->r[2] = PAGE_BYTES;
    memory_region_init_ram(&s->ram, OBJECT(dev), "gas-arena", ARENA, &error_fatal);
    memory_region_init_io(&s->control, OBJECT(dev), &gas_ops, s, "gas-control", 4096);
    pci_register_bar(dev, 0, PCI_BASE_ADDRESS_SPACE_MEMORY, &s->control);
    pci_register_bar(dev, 1, PCI_BASE_ADDRESS_MEM_TYPE_64, &s->ram);
}

static void gas_class(ObjectClass *klass, void *data)
{
    PCIDeviceClass *p = PCI_DEVICE_CLASS(klass);
    p->vendor_id = 0x607d;
    p->device_id = 0xf153;
    p->revision = 1;
    p->class_id = PCI_CLASS_OTHERS;
    p->realize = gas_realize;
    DEVICE_CLASS(klass)->hotpluggable = false;
}

static const TypeInfo gas_info = {
    .name = TYPE_GAS_PROBE, .parent = TYPE_PCI_DEVICE,
    .instance_size = sizeof(GasProbe), .class_init = gas_class,
    .interfaces = (InterfaceInfo[]){{ INTERFACE_CONVENTIONAL_PCI_DEVICE }, {}},
};
static void gas_register_types(void) { type_register_static(&gas_info); }
type_init(gas_register_types)
