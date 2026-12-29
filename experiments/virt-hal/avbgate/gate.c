// SPDX-License-Identifier: GPL-2.0+
#include <command.h>
#include <blk.h>
#include <part.h>
#include <malloc.h>
#include <cpu_func.h>
#include <asm/io.h>
#include <asm/system.h>
#include <../lib/libavb/libavb.h>
#include "root.h"

static struct blk_desc *disk;
static u64 floor_index;
static void tx(u8 b) { writel(b,(void *)0x9040000); }
static u8 rx(void) {
    while (readl((void *)0x9040018) & 16) {}
    return readl((void *)0x9040000);
}
static AvbIOResult size_of(AvbOps *o,const char *n,u64 *sz) {
    struct disk_partition p;
    if (part_get_info_by_name(disk,n,&p)<0) return AVB_IO_RESULT_ERROR_NO_SUCH_PARTITION;
    *sz=p.size*512ULL;
    return AVB_IO_RESULT_OK;
}
static AvbIOResult guid(AvbOps *o,const char *n,char *b,size_t len) {
    struct disk_partition p;
    if (part_get_info_by_name(disk,n,&p)<0) return AVB_IO_RESULT_ERROR_NO_SUCH_PARTITION;
    if (strlcpy(b,p.uuid,len)>=len) return AVB_IO_RESULT_ERROR_IO;
    return AVB_IO_RESULT_OK;
}
static AvbIOResult readpart(AvbOps *o,const char *n,s64 off,size_t count,void *buf,size_t *got) {
    struct disk_partition p;
    u8 block[512] __aligned(128);
    *got=0;
    if (part_get_info_by_name(disk,n,&p)<0) return AVB_IO_RESULT_ERROR_NO_SUCH_PARTITION;
    if (p.start>disk->lba || p.size>disk->lba-p.start || p.size>8192)
        return AVB_IO_RESULT_ERROR_IO;
    s64 total=p.size*512;
    if (off<0) off+=total;
    if (off<0 || off>total) return AVB_IO_RESULT_ERROR_RANGE_OUTSIDE_PARTITION;
    count=min(count,(size_t)(total-off));
    while (*got<count) {
        size_t skip=off%512, bytes=min(count-*got,512-skip);
        if (blk_dread(disk,p.start+off/512,1,block)!=1) return AVB_IO_RESULT_ERROR_IO;
        memcpy((u8 *)buf+*got,block+skip,bytes);
        *got+=bytes;
        off+=bytes;
    }
    return AVB_IO_RESULT_OK;
}
static AvbIOResult root_key(AvbOps *o,const u8 *key,size_t len,const u8 *meta,size_t m,bool *ok) {
    *ok=key && !m && len==sizeof(root_bin) && !memcmp(key,root_bin,len);
    return AVB_IO_RESULT_OK;
}
static AvbIOResult index_read(AvbOps *o,size_t loc,u64 *v) {
    if (loc) return AVB_IO_RESULT_ERROR_IO;
    *v=floor_index;
    return AVB_IO_RESULT_OK;
}
// This ROM has no unlock path. The only permitted key is compiled in.
static AvbIOResult lock_state(AvbOps *o,bool *unlocked) {
    *unlocked=false;
    return AVB_IO_RESULT_OK;
}
static void gate(void) {
    #ifdef PROBE_V4
    const char *parts[]={"boot","init_boot","vendor_boot",NULL};
#else
    const char *parts[]={"boot",NULL};
#endif
    AvbSlotVerifyData *d=NULL;
    AvbOps ops={.read_from_partition=readpart,.get_size_of_partition=size_of,
        .get_unique_guid_for_partition=guid,.read_rollback_index=index_read,
        .validate_vbmeta_public_key=root_key,.read_is_device_unlocked=lock_state};
    printf("GATE EL%u\n",current_el());
    if (current_el()!=3 || run_command("virtio scan",0)) return;
    disk=blk_get_devnum_by_uclass_id(UCLASS_VIRTIO,0);
    if (!disk || disk->blksz!=512) return;
    tx('S');
    for (int i=0;i<8;i++) floor_index=(floor_index<<8)|rx();
    AvbSlotVerifyResult r=avb_slot_verify(&ops,parts,"",AVB_SLOT_VERIFY_FLAGS_NONE,
        AVB_HASHTREE_ERROR_MODE_RESTART_AND_INVALIDATE,&d);
    printf("LIBAVB result=%d floor=%llu\n",r,(unsigned long long)floor_index);
    if (r!=AVB_SLOT_VERIFY_RESULT_OK) { tx('0'+r); return; }
#ifdef PROBE_V4
    if (!d || d->num_loaded_partitions!=3 || d->num_vbmeta_images!=1 ||
        d->rollback_indexes[0]!=9 || floor_index>=9) return;
    unsigned seen=0;
    for (int i=0;i<3;i++) {
        AvbPartitionData *part=&d->loaded_partitions[i];
        if (part->data_size<8192) return;
        const u8 *b=part->data;
        if (!strcmp(part->partition_name,"vendor_boot")) {
            if (memcmp(b,"VNDRBOOT",8) || le32_to_cpu(*(u32 *)(b+8))!=4) return;
            seen|=4;
        } else {
            if (memcmp(b,"ANDROID!",8) || le32_to_cpu(*(u32 *)(b+40))!=4) return;
            if (!strcmp(part->partition_name,"boot")) seen|=1;
            else if (!strcmp(part->partition_name,"init_boot")) seen|=2;
            else return;
        }
        printf("V4 %s verified size=%lu\n",part->partition_name,(ulong)part->data_size);
    }
    if (seen==7) tx('V'); // verify only, never authorize an update
#else
    if (!d || d->num_loaded_partitions!=1 || d->num_vbmeta_images!=1 ||
        strcmp(d->loaded_partitions[0].partition_name,"boot") ||
        d->loaded_partitions[0].data_size!=4096 ||
        d->rollback_indexes[0]!=9 || floor_index>=9) return;
    // Only the exact locally built diagnostic payload may execute in EL3.
    void *p=d->loaded_partitions[0].data;
    if (memcmp(p,pass_bin,4096) && memcmp(p,fail_bin,4096)) return;
    flush_cache((ulong)p,4096);
    invalidate_icache_all();
    unsigned answer=((unsigned (*)(unsigned))p)(13);
    printf("PAYLOAD returned=%u\n",answer);
    if (answer!=91) { tx('F'); return; }
    tx('P');
    for (int i=0;i<32;i++) tx(rx());
    tx(d->rollback_indexes[0]);
    if (rx()=='C') printf("LEDGER acknowledged\n");
#endif
}
void virt_gate(void) {
    gate();
    for (;;) asm volatile("wfi");
}
