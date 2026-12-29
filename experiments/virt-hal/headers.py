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
for row in Path("extra.lock").read_text().splitlines():
    sha,root,name=row.split()
    org,repo,base=root.split("/",2)
    url=f"https://android.googlesource.com/platform/{org}/{repo}/+/refs/tags/android-15.0.0_r1/{base}/{name}?format=TEXT"
    data=base64.b64decode(urllib.request.urlopen(url,timeout=15).read(),validate=True)
    if hashlib.sha256(data).hexdigest()!=sha:raise ValueError(name)
    dst=Path("platform",name)
    dst.parent.mkdir(parents=True,exist_ok=True)
    dst.write_bytes(data)
for i in range(22):
    p=subprocess.run([sys.argv[1],"-std=c++17","-I.","-Iplatform","-Ihdr","-E","Main.cpp"],stdout=subprocess.DEVNULL,stderr=subprocess.PIPE,text=True)
    m=re.search("fatal error: '([a-zA-Z0-9_./-]+)' file not found",p.stderr)
    if not m or ".." in m[1] or m[1].startswith("/"):break
    name=m[1]
    for root in roots.get(name.split("/")[0],[]):
        org,repo,base=root.split("/",2)
        try:
            url=f"https://android.googlesource.com/platform/{org}/{repo}/+/refs/tags/android-15.0.0_r1/{base}/{name}?format=TEXT"
            data=base64.b64decode(urllib.request.urlopen(url,timeout=8).read(500000),validate=True)
        except OSError:continue
        if data.startswith(b".."):continue
        print("EXTRA",hashlib.sha256(data).hexdigest(),root,name)
        dst=Path("platform",name)
        dst.parent.mkdir(parents=True,exist_ok=True)
        dst.write_bytes(data)
        break
    else:break
