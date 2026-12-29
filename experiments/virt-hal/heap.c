// SPDX-License-Identifier: MIT
#include <linux/dma-heap.h>
#include <linux/dma-buf.h>
#include <sys/mman.h>
#include <sys/ioctl.h>
#include <unistd.h>
#include <fcntl.h>
#include <stdio.h>
int main(void) {
    int h=open("/dev/dma_heap/system",O_RDONLY|O_CLOEXEC);
    if(h<0){perror("SKIP Linux heap");return 77;}
    struct dma_heap_allocation_data d={.len=4096,.fd_flags=O_RDWR|O_CLOEXEC};
    if(ioctl(h,DMA_HEAP_IOCTL_ALLOC,&d)){perror("heap alloc");return 1;}
    close(h);
    int second=dup(d.fd);
    if(second<0)return 2;
    for(int pass=0;pass<2;pass++){
        int fd=pass?second:(int)d.fd;
        unsigned *p=mmap(NULL,d.len,PROT_READ|PROT_WRITE,MAP_SHARED,fd,0);
        if(p==MAP_FAILED)return 3;
        struct dma_buf_sync sync={.flags=DMA_BUF_SYNC_RW|DMA_BUF_SYNC_START};
        if(ioctl(fd,DMA_BUF_IOCTL_SYNC,&sync))return 4;
        if(!pass)p[7]=0x12345678;
        unsigned value=p[7];
        sync.flags=DMA_BUF_SYNC_RW|DMA_BUF_SYNC_END;
        if(ioctl(fd,DMA_BUF_IOCTL_SYNC,&sync)||munmap(p,d.len)||close(fd))return 5;
        if(value!=0x12345678)return 6;
    }
    puts("Linux DMA heap 4096 duplicate fd CPU sync write/read close OK");
    return 0;
}
