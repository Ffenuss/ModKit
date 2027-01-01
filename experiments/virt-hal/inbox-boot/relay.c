// Android 15 virt guest. No protocol negotiation, FD passing, filesystem storage or network.
#define _GNU_SOURCE
#include <sys/socket.h>
#include <sys/un.h>
#include <unistd.h>
#include <fcntl.h>
#include <poll.h>
#include <stddef.h>
#include <string.h>
#include <errno.h>
#include <stdio.h>
#include <signal.h>
static int line(int fd,char *b,int max,int timeout) {
    for(int i=0;i<max;i++){
        struct pollfd f={fd,POLLIN,0};
        if(poll(&f,1,timeout)!=1||read(fd,b+i,1)!=1)return -1;
        if(b[i]=='\n')return i+1;
        if(b[i]<32||b[i]>126)return -1;
        timeout=200;
    }
    return -1;
}
static void serve(int c,int port){
    char label[256]={0}, q[33], a[640];
    socklen_t len=sizeof(label)-1;
    static const char expected[]="u:r:vendor_waves_bridge:s0:";
    if(getsockopt(c,SOL_SOCKET,SO_PEERSEC,label,&len)||
       strncmp(label,expected,sizeof(expected)-1))return;
    for(;;){
        struct pollfd f[]={{port,POLLIN,0},{c,POLLIN,0}};
        if(poll(f,2,15000)<=0||f[1].revents)return;
        if(line(port,q,sizeof q,250)!=33||strspn(q,"0123456789abcdef")!=32)return;
        if(write(c,q,33)!=33)return;
        int n=line(c,a,sizeof a,8000);
        if(n<42||memcmp(a,"MODE1:",6)||memcmp(a+6,q,32)||a[38]!=':')return;
        if(write(port,a,n)!=n)return;
    }
}
int main(void){
    signal(SIGPIPE,SIG_IGN);
    int fd=socket(AF_UNIX,SOCK_STREAM|SOCK_CLOEXEC,0);
    struct sockaddr_un addr={.sun_family=AF_UNIX,.sun_path="\0virt.mode.v1"};
    if(fd<0||bind(fd,(struct sockaddr*)&addr,offsetof(struct sockaddr_un,sun_path)+sizeof("\0virt.mode.v1")-1)||listen(fd,1))return 1;
    int port=open("/dev/vport3p1",O_RDWR|O_CLOEXEC|O_NONBLOCK|O_NOFOLLOW);
    if(port<0)return 2;
    for(;;){
        struct pollfd f[]={{fd,POLLIN,0},{port,POLLIN,0}};
        if(poll(f,2,-1)<0)return 3;
        if(f[1].revents&POLLIN){char drop[33];if(line(port,drop,sizeof drop,250)<0)return 4;}
        if(f[1].revents&(POLLHUP|POLLERR))return 5;
        if(f[0].revents&POLLIN){
            int c=accept4(fd,NULL,NULL,SOCK_NONBLOCK|SOCK_CLOEXEC);
            if(c<0)return 6;
            serve(c,port);
            close(c);
        }
    }
}
