// SPDX-License-Identifier: MIT
#define _GNU_SOURCE
#include <drm/drm.h>
#include <drm/drm_mode.h>
#include <stdint.h>
#include <fcntl.h>
#include <unistd.h>
#include <termios.h>
#include <sys/mount.h>
#include <sys/mman.h>
#include <sys/ioctl.h>
#include <sys/reboot.h>
#include <poll.h>
#include <stdlib.h>
#include <stdio.h>

#define OK(x) do { if (!(x)) { perror(#x); reboot(RB_POWER_OFF); for (;;) pause(); } } while (0)
#define CMD(n,v) OK(ioctl(fd,DRM_IOCTL_MODE_##n,&(v))==0)
#define PTR(a) ((uintptr_t)(a))
enum { W=640,H=480 };
struct buffer { uint32_t *map,id,pitch; };

static struct buffer alloc_fb(int fd){
    struct drm_mode_create_dumb d={.width=W,.height=H,.bpp=32};
    CMD(CREATE_DUMB,d);
    OK(d.pitch>=W*4 && d.size>=(uint64_t)d.pitch*H);
    struct drm_mode_map_dumb m={.handle=d.handle};
    CMD(MAP_DUMB,m);
    void *p=mmap(NULL,d.size,PROT_READ|PROT_WRITE,MAP_SHARED,fd,m.offset);
    OK(p!=MAP_FAILED);
    struct drm_mode_fb_cmd fb={.width=W,.height=H,.pitch=d.pitch,.bpp=32,.depth=24,.handle=d.handle};
    CMD(ADDFB,fb);
    return (struct buffer){p,fb.fb_id,d.pitch/4};
}

static uint32_t draw(struct buffer *fb,int id,int ram,int disk,uint32_t *center){
    uint32_t hash=2166136261u;
    for(int y=0;y<H;y++) for(int x=0;x<W;x++){
        uint32_t rgb=(id?0x4f2375:0x143657)^((x/40+y/40)%2?0x171717:0);
        if(y>70 && y<410 && x>80 && x<560)
            rgb=((disk*57+id*41+30)%256<<16)|((ram*81+130)%256<<8)|(id?222:68);
        if(y>425 && x<24+disk*32)rgb=0xf6d35b;
        if(y<40 && x>ram*35 && x<ram*35+26)rgb=0x50ffbb;
        fb->map[y*fb->pitch+x]=rgb;
        if(x==W/2 && y==H/2)*center=rgb;
        for(int k=16;k>=0;k-=8) hash=(hash^((rgb>>k)&255))*16777619u;
    }
    return hash;
}
static int device(const char *path){
    int fd=-1;
    for(int n=0;n<100 && fd<0;n++){fd=open(path,O_RDWR);if(fd<0)usleep(50000);}
    if(fd<0)perror(path);
    OK(fd>=0);
    return fd;
}
int main(int argc,char **argv){
    setbuf(stdout,NULL);
    struct termios t;
    OK(!tcgetattr(0,&t));
    cfmakeraw(&t);
    OK(!tcsetattr(0,TCSANOW,&t));
    OK(!mount("devtmpfs","/dev","devtmpfs",0,NULL));
    int fd=device("/dev/dri/card0"),block=device("/dev/vda");
    int id=argc>1 && argv[1][0]=='B';
    uint32_t connectors[8],crtcs[8];
    struct drm_mode_card_res res={.count_crtcs=8,.crtc_id_ptr=PTR(crtcs),
        .count_connectors=8,.connector_id_ptr=PTR(connectors)};
    CMD(GETRESOURCES,res);
    OK(res.count_crtcs==1 && res.count_connectors==1);
    struct drm_mode_get_connector conn={.connector_id=connectors[0]};
    CMD(GETCONNECTOR,conn);
    struct drm_mode_modeinfo modes[128];
    OK(conn.count_modes>0 && conn.count_modes<=128);
    conn.modes_ptr=PTR(modes);
    conn.count_modes=128;
    conn.count_props=conn.count_encoders=0;
    CMD(GETCONNECTOR,conn);
    OK(conn.count_modes<=128);
    unsigned i=0;
    while(i<conn.count_modes && (modes[i].hdisplay!=W || modes[i].vdisplay!=H))i++;
    printf("KMS id=%d modes=%u index=%u crtc=%u\n",id,conn.count_modes,i,crtcs[0]);
    OK(i<conn.count_modes);
    struct buffer fb[2]={alloc_fb(fd),alloc_fb(fd)};
    unsigned char ram=0,disk=0,cmd;
    OK(pread(block,&disk,1,0)==1 && disk<=15);
    for(unsigned seq=0;;seq++){
        struct buffer *back=&fb[seq%2];
        uint32_t center=0,hash=draw(back,id,ram,disk,&center);
        if(!seq){
            struct drm_mode_crtc c={.crtc_id=crtcs[0],.fb_id=back->id,.mode=modes[i],
                .mode_valid=1,.count_connectors=1,.set_connectors_ptr=PTR(connectors)};
            CMD(SETCRTC,c);
        }else{
            struct drm_mode_crtc_page_flip flip={.crtc_id=crtcs[0],.fb_id=back->id,
                .flags=DRM_MODE_PAGE_FLIP_EVENT,.user_data=seq};
            CMD(PAGE_FLIP,flip);
            struct pollfd p={fd,POLLIN,0};
            OK(poll(&p,1,4000)>0);
            struct drm_event_vblank event;
            OK(read(fd,&event,sizeof event)==sizeof event);
            OK(event.base.type==DRM_EVENT_FLIP_COMPLETE && event.user_data==seq);
        }
        printf("FRAME %c %u %u %u %08x %06x %u\n",'A'+id,seq,ram,disk,hash,center,back->id);
        OK(read(0,&cmd,1)==1);
        if(cmd=='q'){reboot(RB_POWER_OFF);for(;;)pause();}
        OK(cmd=='+' && seq<15);
        ram++;
        disk=(disk+1)&15;
        OK(pwrite(block,&disk,1,0)==1 && !fsync(block));
    }
}
