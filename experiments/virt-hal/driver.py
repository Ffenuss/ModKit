# Bounded dependency discovery, never substitute generated definitions.
import subprocess,sys,re,hashlib,urllib.request,urllib.error,base64
from pathlib import Path
roots={
"drm_fourcc.h":["external/libdrm/include/drm"],
"drm.h":["external/libdrm/include/drm"],
"drm_mode.h":["external/libdrm/include/drm"],
"BufferAllocator":["system/memory/libdmabufheap/include"],
"drv_priv.h":["external/minigbm/."],
"drv_helpers.h":["external/minigbm/."],
"util.h":["external/minigbm/."],
"cros_gralloc":["external/minigbm/."],

"fmq":["system/libfmq/base","system/libfmq/include","system/libfmq/base/include","system/libfmq/include_base"],

"meminfo":["system/memory/libmeminfo/include"],
"nativebase":["frameworks/native/libs/nativebase/include"],
"sys":["bionic/libc/include"],
"utils":["system/core/libutils/binder/include","system/core/libutils/include"],
"cutils":["system/core/libcutils/include"],
"android-base":["system/libbase/include"],
"hidl":["system/libhidl/base/include","system/libhidl/transport/include"],
"log":["system/logging/liblog/include"],
"system":["system/core/libsystem/include","frameworks/native/libs/nativewindow/include"],
"hardware":["hardware/libhardware/include_all"],
"linux":["bionic/libc/kernel/uapi"],
"aidlcommonsupport":["system/tools/aidl/aidl_to_ndk"],
"gralloctypes":["frameworks/native/libs/gralloc/types/include"],
"hwbinder":["system/libhwbinder/include"],
"android":["frameworks/native/libs/nativebase/include","frameworks/native/libs/nativewindow/include"],
}

roots.update({"sync":["system/core/libsync/include","system/core/libsync/include_ndk","system/core/libsync/include_private","system/core/libsync/include_legacy","frameworks/native/libs/sync/include"],"xf86drm.h":["external/libdrm/."],"xf86drmMode.h":["external/libdrm/."],"drm":["external/libdrm/include"],"gralloc":["hardware/libhardware/include_all"],"android":["frameworks/native/libs/nativewindow/include"]})
seen=set()
for i in range(14):
    todo=set()
    for src in sys.argv[2:]:
        p=subprocess.run([sys.argv[1],"-std=c++17","-Igbm","-Igbm/cros_gralloc","-Iplatform","-Ihdr","-M","-MG",src],capture_output=True,text=True)
        todo.update(n for n in p.stdout.split()[1:] if not Path(n).exists() and re.fullmatch(r'[\w./-]+',n))
    print("MISSING",sorted(todo))
    if not todo-seen:break
    for name in sorted(todo-seen):
        seen.add(name)
        if ".." in name or name.startswith("/"):continue
        for root in roots.get(name.split("/")[0],[]):
            org,repo,base=root.split("/",2)
            try:
                url=f"https://android.googlesource.com/platform/{org}/{repo}/+/refs/tags/android-15.0.0_r1/{base}/{name}?format=TEXT"
                data=base64.b64decode(urllib.request.urlopen(url,timeout=15).read(),validate=True)
            except OSError as e:print(url,e);continue
            if data.startswith(b".."):print(data);continue
            print("EXTRA",hashlib.sha256(data).hexdigest(),root,name)
            dst=Path("platform",name)
            dst.parent.mkdir(parents=True,exist_ok=True)
            dst.write_bytes(data)
            break
