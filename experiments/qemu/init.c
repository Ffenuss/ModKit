// SPDX-License-Identifier: GPL-2.0-only
#define _GNU_SOURCE
#include <fcntl.h>
#include <stdio.h>
#include <stdlib.h>
#include <sys/mount.h>
#include <sys/sysinfo.h>
#include <sys/utsname.h>
#include <termios.h>
#include <unistd.h>

static void fail(const char *s) {
    perror(s);
    for (;;) pause();
}

int main(void) {
    struct termios t;
    struct utsname u;
    struct sysinfo m;
    if (tcgetattr(0, &t)) fail("console");
    cfmakeraw(&t);
    if (tcsetattr(0, TCSANOW, &t)) fail("raw");
    if (mount("devtmpfs", "/dev", "devtmpfs", 0, NULL)) fail("mount");
    int fd = -1;
    for (int i=0; i<100 && fd<0; i++) {
        fd = open("/dev/vda", O_RDWR);
        if (fd<0) usleep(20000);
    }
    if (fd<0 || uname(&u) || sysinfo(&m)) fail("vda or sysinfo");
    dprintf(1,"READY %s %s %s pid=%d totalKiB=%lu freeKiB=%lu\n",
            u.sysname,u.release,u.machine,getpid(),m.totalram*m.mem_unit/1024,m.freeram*m.mem_unit/1024);
    unsigned char ram=0, disk=0, c;
    while (read(0,&c,1)==1) {
        if (c>='1' && c<='9') {
            ram=c-'0';
            disk=ram*ram;
            if (pwrite(fd,&disk,1,0)!=1 || fsync(fd)) fail("persist");
        } else if (c!='?') fail("command");
        if (pread(fd,&disk,1,0)!=1) fail("read");
        dprintf(1,"STATE %u %u\n",ram,disk);
    }
    fail("console EOF");
}
