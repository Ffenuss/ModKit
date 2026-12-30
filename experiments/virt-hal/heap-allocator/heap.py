"""Android 15 minigbm: allocate the metadata fd via the Linux DMA heap UAPI.
Keep the pinned cros handle layout and existing mapper CPU-only MAP_SHARED
metadata access. No fallback to memfd on a missing or inaccessible heap.
"""
from pathlib import Path
p = Path("gbm/cros_gralloc/cros_gralloc_driver.cc")
s = p.read_text()
start = s.index("{", s.index("int cros_gralloc_driver::create_reserved_region("))
end = s.index("\n}", start)
assert "allocator_.Alloc(kDmabufSystemHeapName" in s[start:end]
assert "memfd_create_reserved_region" in s[start:end]
s = """#include <linux/dma-heap.h>
#include <sys/ioctl.h>
#include <fcntl.h>
#include <unistd.h>
""" + s[:start] + """{
    (void)buffer_name;
    if (!reserved_region_size || reserved_region_size > (16ULL << 20))
        return -1;
    int heap = open("/dev/dma_heap/system", O_RDONLY | O_CLOEXEC);
    if (heap < 0) {
        ALOGE("metadata heap open failed errno=%d", errno);
        return -1;
    }
    struct dma_heap_allocation_data request = {};
    request.len = reserved_region_size;
    request.fd_flags = O_RDWR | O_CLOEXEC;
    int rc = ioctl(heap, DMA_HEAP_IOCTL_ALLOC, &request);
    int saved = errno;
    close(heap);
    if (rc < 0) {
        ALOGE("metadata DMA_HEAP_IOCTL_ALLOC failed errno=%d", saved);
        return -1;
    }
    return static_cast<int>(request.fd);""" + s[end:]
p.write_text(s)
