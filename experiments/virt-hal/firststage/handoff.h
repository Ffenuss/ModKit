// SPDX-License-Identifier: GPL-2.0+
#include <env.h>
#include <asm/global_data.h>
#include <linux/libfdt.h>
DECLARE_GLOBAL_DATA_PTR;

// Single CPU, virt GICv2. Keep secure timer and secure PL011 interrupts
// in Group 0. Route normal guest timer, UART0 and PCI to Group 1.
static void normal_irqs(void) {
    void *dist=(void *)0x08000000;
    writel(BIT(27)|BIT(30)|0xffff, dist+0x80);
    writel(BIT(1)|BIT(3)|BIT(4)|BIT(5)|BIT(6), dist+0x84);
    // GICv2m MSI range 80..143 and virt RTC.
    writel(0xffff0000,dist+0x88);
    writel(0xffffffff,dist+0x8c);
    writel(0x0000ffff,dist+0x90);
    writel(readl(dist+0x84)|BIT(2),dist+0x84);
    // GICv2 nonsecure PMR writes require a nonsecure priority at entry.
    writel(0xff,(void *)0x08010004);
    asm volatile("dsb sy" ::: "memory");
}

static void handoff(AvbSlotVerifyData *d) {
    const u8 *kernel=NULL,*init=NULL,*vendor=NULL;
    u32 k=0,rd=0,vr=0;
    for (int i=0;i<3;i++) {
        AvbPartitionData *part=&d->loaded_partitions[i];
        const u8 *b=part->data;
        size_t avail=part->data_size-4096;
        if (!strcmp(part->partition_name,"boot")) {
            k=le32_to_cpu(*(u32 *)(b+8));
            if (k<64 || k>avail || k>0x05000000 || memcmp(b+4096+56,"ARM\x64",4)) { printf("handoff refused at %d\n",__LINE__); return; }
            kernel=b+4096;
        } else if (!strcmp(part->partition_name,"init_boot")) {
            rd=le32_to_cpu(*(u32 *)(b+12));
            if (!rd || rd>avail || rd>0x02000000) { printf("handoff refused at %d\n",__LINE__); return; }
            init=b+4096;
        } else if (!strcmp(part->partition_name,"vendor_boot")) {
            vr=le32_to_cpu(*(u32 *)(b+24));
            printf("vendor page=%u ramdisk=%u\n",le32_to_cpu(*(u32 *)(b+12)),vr);
            if (le32_to_cpu(*(u32 *)(b+12))!=4096 || !vr || vr>avail || vr>0x00400000) { printf("handoff refused at %d\n",__LINE__); return; }
            vendor=b+4096;
        }
    }
    if (!kernel || !init || !vendor || fdt_check_header(gd->fdt_blob)) { printf("handoff refused at %d\n",__LINE__); return; }
    // Use trusted host QEMU DT, not disk-provided device addresses.
    if (fdt_open_into(gd->fdt_blob,(void *)0x49000000,0x300000)) { printf("handoff refused at %d\n",__LINE__); return; }
    memcpy((void *)0x42000000,kernel,k);
    memcpy((void *)0x50000000,vendor,vr);
    memcpy((void *)(0x50000000UL+vr),init,rd);
    char args[2048],cmd[100];
    int len=snprintf(args,sizeof(args),"console=ttyAMA0,115200 earlycon=pl011,0x9000000 loglevel=7 initcall_debug panic=0 androidboot.hardware=virt androidboot.console=ttyAMA0 %s",d->cmdline?d->cmdline:"");
    if (len<0 || len>=sizeof(args) || env_set("bootargs",args)) { printf("handoff refused at %d\n",__LINE__); return; }
    snprintf(cmd,sizeof(cmd),"booti 42000000 50000000:%x 49000000",vr+rd);
    // Read-only trial: no commit capability requested. Host closes its
    // request decoder before granting permission to leave the gate.
    tx('V');
    if (rx()!='C') { printf("handoff refused at %d\n",__LINE__); return; }
    printf("CHANNEL CLOSED floor=%llu kernel=%u init=%u vendor=%u\n",(unsigned long long)floor_index,k,rd,vr);
    normal_irqs();
    run_command(cmd,0);
}
