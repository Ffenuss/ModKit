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
"aidlcommonsupport":["hardware/interfaces/common/support/include","hardware/interfaces/common/aidl/aidl_api","hardware/interfaces/common/aidl/support/include","system/tools/aidl/aidl_to_ndk","system/tools/aidl/aidlcommonsupport/include","frameworks/native/libs/binder/ndk/include_cpp"],
"gralloctypes":["frameworks/native/libs/gralloc/types/include"],
"hwbinder":["system/libhwbinder/include"],
"android":["frameworks/native/libs/binder/ndk/include_platform","frameworks/native/libs/nativewindow/include-private","frameworks/native/libs/nativebase/include","frameworks/native/libs/nativewindow/include"],
}
import time
def read_url(url,timeout):
    for attempt in range(3):
        try:return urllib.request.urlopen(url,timeout=timeout).read(500000)
        except urllib.error.HTTPError as e:
            if attempt==2 or e.code not in (429,502,503):raise
            time.sleep(60 if e.code==429 else 3)
for row in Path("extra.lock").read_text().splitlines():
    sha,root,name=row.split()
    org,repo,base=root.split("/",2)
    url=f"https://android.googlesource.com/platform/{org}/{repo}/+/refs/tags/android-15.0.0_r1/{base}/{name}?format=TEXT"
    data=base64.b64decode(read_url(url,15),validate=True)
    if hashlib.sha256(data).hexdigest()!=sha:raise ValueError(name)
    dst=Path("platform",name)
    dst.parent.mkdir(parents=True,exist_ok=True)
    dst.write_bytes(data)

roots.update({"apex":["frameworks/native/libs/nativewindow/include"],"ui":["frameworks/native/libs/ui/include"],"vndk":["frameworks/native/libs/nativewindow/include"],"sync":["system/core/libsync/include"],"nativewindow":["frameworks/native/libs/nativewindow/include"],"android-base":["system/libbase/include"]})
from concurrent.futures import ThreadPoolExecutor
def obtain(name):
    if name.startswith("graphics-"):name="system/"+name
    if ".." in name or not re.fullmatch(r'[\w./-]+',name):return False
    for root in roots.get(name.split("/")[0],[]):
        org,repo,base=root.split("/",2)
        try:
            url=f"https://android.googlesource.com/platform/{org}/{repo}/+/refs/tags/android-15.0.0_r1/{base}/{name}?format=TEXT"
            data=base64.b64decode(read_url(url,10),validate=True)
        except OSError:continue
        if data.startswith(b".."):continue
        print("EXTRA",hashlib.sha256(data).hexdigest(),root,name,flush=True)
        dst=Path("platform",name)
        dst.parent.mkdir(parents=True,exist_ok=True)
        dst.write_bytes(data)
        return True
    return False
for n in ("android/hardware_buffer.h","android/data_space.h","hardware/hardware.h","hardware/gralloc.h"):
    obtain(n)
seen=set()
for i in range(12):
    missing=set()
    for src in ["Main.cpp","cros_gralloc/aidl/Allocator.cpp"]:
        p=subprocess.run([sys.argv[1],"-std=c++17","-I.","-Iplatform","-Ihdr","-M","-MG",src],capture_output=True,text=True)
        missing.update(n for n in p.stdout.replace("\\\n"," ").split()[1:] if not Path(n).exists())
    todo=sorted(missing-seen)
    print("UNRESOLVED",sorted(missing))
    if not todo:break
    seen.update(todo)
    with ThreadPoolExecutor(4) as pool:list(pool.map(obtain,todo))
