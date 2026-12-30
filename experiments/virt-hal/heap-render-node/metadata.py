from pathlib import Path
p=Path("build.sh")
s=p.read_text()
old="""      struct stat metadata;
      if (fstat(hnd->handle->data[1], &metadata) != 0 || !S_ISREG(metadata.st_mode))
         return -EINVAL;"""
assert s.count(old)==1
s=s.replace(old,"""      /* Packed Android 15 cros_gralloc_handle (4af8e07), after native_handle.
       * 5 fd slots + 12 plane words + 5 scalar + 4 modifier/flags +
       * 3 magic/stride/format + 2 usage = 31. Three size fields follow
       * at 31 (planes), 32 (reserved bytes), 34 (total bytes). */
      const int *words = hnd->handle->data;
      if (hnd->handle->numInts != 34 || words[31] != 1 ||
          words[1] < 0 || words[0] == words[1]) {
         mesa_loge("minigbm unexpected RGB layout ints=%d",hnd->handle->numInts);
         return -EINVAL;
      }
      uint64_t reserved;
      memcpy(&reserved, words+32, sizeof(reserved));
      struct stat metadata;
      if (reserved == 0 || reserved > (16u << 20) ||
          fstat(words[1], &metadata) != 0 || metadata.st_size < (off_t)reserved ||
          metadata.st_size > (16 << 20) ||
          lseek(words[1],0,SEEK_END) != metadata.st_size ||
          lseek(words[1],0,SEEK_SET) != 0) {
         mesa_loge("minigbm invalid reserved DMA-BUF size");
         return -EINVAL;
      }""")
s=s.replace('#include <sys/stat.h>', '#include <sys/stat.h>'+chr(92)+'n#include <unistd.h>'+chr(92)+'n#include <string.h>')
p.write_text(s)
