// SPDX-License-Identifier: MIT
#include <stdio.h>
#include <stdint.h>
#include <string.h>
#include <fcntl.h>
#include <unistd.h>
#include <sys/mman.h>
#include <sys/mount.h>
#include <sys/reboot.h>
#include <sys/ioctl.h>
#include <drm/virtgpu_drm.h>

#define CHECK(x) do { if (!(x)) { perror(#x); return 1; } } while (0)
#define GPU(op, arg) CHECK(ioctl(fd, DRM_IOCTL_VIRTGPU_##op, &(arg)) == 0)

static int run(void) {
    CHECK(mount("devtmpfs", "/dev", "devtmpfs", 0, NULL) == 0);
    int fd = -1;
    for (int i = 0; i < 100 && fd < 0; i++) {
        fd = open("/dev/dri/renderD128", O_RDWR);
        if (fd < 0) usleep(50000);
    }
    CHECK(fd >= 0);
    uint64_t mask = 0;
    struct drm_virtgpu_getparam p = {
        .param=VIRTGPU_PARAM_SUPPORTED_CAPSET_IDs, .value=(uintptr_t)&mask
    };
    GPU(GETPARAM,p);
    printf("DRM capsets=%#lx\n",(unsigned long)mask);
    CHECK(mask & (1ULL << 8));
    uint32_t caps[64] = {0};
    struct drm_virtgpu_get_caps g = {
        .cap_set_id=8,.cap_set_ver=0,.addr=(uintptr_t)caps,.size=sizeof caps
    };
    GPU(GET_CAPS,g);
    printf("DRM GLES words=%x,%x,%x,%x\n",caps[0],caps[1],caps[2],caps[3]);
    struct drm_virtgpu_context_set_param param = {
        .param=VIRTGPU_CONTEXT_PARAM_CAPSET_ID,.value=8
    };
    struct drm_virtgpu_context_init ctx = {.num_params=1,.ctx_set_params=(uintptr_t)&param};
    GPU(CONTEXT_INIT,ctx);
    struct drm_virtgpu_resource_create c = {
        .target=2,.format=67,.bind=2,.width=32,.height=32,.depth=1,
        .array_size=1,.size=4096,.stride=128
    };
    GPU(RESOURCE_CREATE,c);
    printf("DRM resource=%u bo=%u\n",c.res_handle,c.bo_handle);
    CHECK(c.res_handle && c.bo_handle);
    struct drm_virtgpu_map map = {.handle=c.bo_handle};
    GPU(MAP,map);
    unsigned char *mem = mmap(NULL,4096,PROT_READ|PROT_WRITE,MAP_SHARED,fd,map.offset);
    CHECK(mem != MAP_FAILED);
    struct drm_virtgpu_3d_transfer_to_host tx = {.bo_handle=c.bo_handle,.box={0,0,0,32,32,1}};
    struct drm_virtgpu_3d_transfer_from_host rx = {.bo_handle=c.bo_handle,.box={0,0,0,32,32,1}};
    struct drm_virtgpu_3d_wait w = {.handle=c.bo_handle};
    unsigned char expected[4096];
    for (int pass=1; pass<=2; pass++) {
        for (int i=0;i<4096;i++) expected[i]=(i*37+(i>>8)+pass*71)&255;
        memcpy(mem,expected,4096);
        GPU(TRANSFER_TO_HOST,tx);
        GPU(WAIT,w);
        memset(mem,0,4096);
        GPU(TRANSFER_FROM_HOST,rx);
        GPU(WAIT,w);
        CHECK(!memcmp(mem,expected,4096));
        printf("DRM roundtrip=%d bytes=4096\n",pass);
    }
    munmap(mem,4096);
    close(fd);
    return 0;
}
int main(void) {
    setbuf(stdout,NULL);
    puts(run() ? "DRM FAIL" : "DRM PASS");
    reboot(RB_POWER_OFF);
    for (;;) pause();
}
