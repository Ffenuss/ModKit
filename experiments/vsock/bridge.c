// SPDX-License-Identifier: Apache-2.0
#define _GNU_SOURCE
#include <sys/socket.h>
#include <sys/un.h>
#include <sys/stat.h>
#include <sys/resource.h>
#include <sys/time.h>
#include <unistd.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#include <gfxstream/virtio-gpu-gfxstream-renderer.h>
#define REQUIRE(x) do { if(!(x)){perror(#x); return 1;} }while(0)
static unsigned fences;
static void fence(void *cookie,struct stream_renderer_fence *f) {
    if(cookie==&fences && f)__atomic_add_fetch(&fences,1,__ATOMIC_RELAXED);
}
static int render(unsigned char *pixels,unsigned char *out) {
    struct stream_renderer_param p[]={
        {STREAM_RENDERER_PARAM_USER_DATA,(uintptr_t)&fences},
        {STREAM_RENDERER_PARAM_FENCE_CALLBACK,(uintptr_t)fence},
        {STREAM_RENDERER_PARAM_RENDERER_FLAGS,STREAM_RENDERER_FLAGS_USE_EGL_BIT|STREAM_RENDERER_FLAGS_USE_GLES_BIT|STREAM_RENDERER_FLAGS_USE_SURFACELESS_BIT},
        {STREAM_RENDERER_PARAM_WIN0_WIDTH,16},{STREAM_RENDERER_PARAM_WIN0_HEIGHT,16}};
    REQUIRE(stream_renderer_init(p,5)==0);
    struct stream_renderer_resource_create_args a={.handle=1,.target=2,.format=67,.bind=2,.width=16,.height=16,.depth=1,.array_size=1};
    struct stream_renderer_box b={0,0,0,16,16,1};
    struct iovec src={pixels,1024},dst={out,1024};
    REQUIRE(stream_renderer_resource_create(&a,&src,1)==0);
    REQUIRE(stream_renderer_transfer_write_iov(1,0,0,64,0,&b,0,NULL,0)==0);
    REQUIRE(stream_renderer_transfer_read_iov(1,0,0,64,0,&b,0,&dst,1)==0);
    stream_renderer_resource_unref(1);
    stream_renderer_teardown();
    REQUIRE(!memcmp(pixels,out,1024));
    return 0;
}
int main(int argc,char **argv) {
    REQUIRE(argc==2);
    int cid=atoi(argv[1]);
    REQUIRE(cid==3||cid==4);
    umask(0077);
    alarm(60);
    int listener=socket(AF_UNIX,SOCK_STREAM|SOCK_CLOEXEC,0);
    struct sockaddr_un addr={.sun_family=AF_UNIX,.sun_path="host_4050"};
    REQUIRE(bind(listener,(void*)&addr,sizeof addr)==0 && listen(listener,1)==0);
    for(int t=0;t<3;t++){
        int fd=accept(listener,NULL,NULL);
        REQUIRE(fd>=0);
        struct ucred peer;
        socklen_t n=sizeof peer;
        REQUIRE(!getsockopt(fd,SOL_SOCKET,SO_PEERCRED,&peer,&n)&&peer.uid==getuid());
        struct timeval timeout={10,0};
        REQUIRE(!setsockopt(fd,SOL_SOCKET,SO_RCVTIMEO,&timeout,sizeof timeout));
        REQUIRE(!setsockopt(fd,SOL_SOCKET,SO_SNDTIMEO,&timeout,sizeof timeout));
        unsigned char h[4],pixels[1024],out[1024]={0};
        REQUIRE(recv(fd,h,4,MSG_WAITALL)==4);
        if(h[0]!=1||h[2]!=4||h[3]!=0||h[1]!=cid){
            unsigned char status=h[1]!=cid?0xe1:0xe0;
            REQUIRE(send(fd,&status,1,MSG_NOSIGNAL)==1);
        } else {
            REQUIRE(recv(fd,pixels,1024,MSG_WAITALL)==1024);
            REQUIRE(render(pixels,out)==0);
            REQUIRE(send(fd,out,1024,MSG_NOSIGNAL)==1024);
            struct rusage u;
            getrusage(RUSAGE_SELF,&u);
            fprintf(stderr,"GFX_OK cid=%d blue=%u maxRSSKiB=%ld\n",cid,out[2],u.ru_maxrss);
        }
        close(fd);
    }
    close(listener);
    unlink(addr.sun_path);
    return 0;
}
