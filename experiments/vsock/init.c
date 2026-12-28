// SPDX-License-Identifier: GPL-2.0-only
#include <sys/socket.h>
#include <linux/vm_sockets.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#include <unistd.h>
#include <sys/time.h>
#include <sys/reboot.h>
#include <errno.h>
#include <signal.h>
static void stop(const char *why) {
    dprintf(1,"GUEST_FAIL %s errno=%d\n",why,errno);
    for (;;) pause();
}
int main(int argc,char **argv) {
    signal(SIGPIPE,SIG_IGN);
    if (argc!=2) stop("args");
    int cid=atoi(argv[1]);
    if(cid!=3 && cid!=4) stop("cid");
    dprintf(1,"GUEST_START %d\n",cid);
    struct sockaddr_vm addr={.svm_family=AF_VSOCK,.svm_cid=VMADDR_CID_HOST,.svm_port=4050};
    unsigned char pixels[1024],reply[1024];
    for(int i=0;i<256;i++){
        pixels[4*i]=(i%16)*16;
        pixels[4*i+1]=(i/16)*16;
        pixels[4*i+2]=cid*50;
        pixels[4*i+3]=255;
    }
    for(int t=0;t<3;t++){
        int fd=socket(AF_VSOCK,SOCK_STREAM,0);
        if(fd<0)stop("socket");
        struct timeval timeout={10,0};
        setsockopt(fd,SOL_SOCKET,SO_RCVTIMEO,&timeout,sizeof timeout);
        setsockopt(fd,SOL_SOCKET,SO_SNDTIMEO,&timeout,sizeof timeout);
        if(connect(fd,(void*)&addr,sizeof addr)) stop("connect");
        unsigned char header[]={1,t==1?7-cid:cid,4,t==0?1:0};
        if(send(fd,header,4,0)!=4)stop("header");
        if(t<2){
            if(recv(fd,reply,1,0)!=1 || reply[0]!=0xe0+t)stop("expected rejection");
            dprintf(1,"REJECT %d %d\n",cid,reply[0]);
        } else {
            if(send(fd,pixels,sizeof pixels,0)!=sizeof pixels)stop("body");
            if(recv(fd,reply,sizeof reply,MSG_WAITALL)!=sizeof reply || memcmp(reply,pixels,sizeof reply))stop("pixels");
            dprintf(1,"PIXELS %d blue=%u bytes=1024\n",cid,reply[2]);
        }
        if(recv(fd,reply,1,0)!=0)stop("EOF");
        close(fd);
    }
    dprintf(1,"GUEST_PASS %d\n",cid);
    reboot(RB_POWER_OFF);
    for(;;)pause();
}
