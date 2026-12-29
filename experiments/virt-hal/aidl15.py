# SPDX-License-Identifier: MIT
import base64, hashlib, re, time, urllib.request, urllib.error
from pathlib import Path
tag="android-15.0.0_r1"
def get(repo,path,out):
    url=f"https://android.googlesource.com/platform/{repo}/+/refs/tags/{tag}/{path}?format=TEXT"
    for i in range(4):
        try:
            with urllib.request.urlopen(url,timeout=20) as r:
                data=base64.b64decode(r.read(500000),validate=True)
            break
        except urllib.error.HTTPError as e:
            if i==3 or (e.code<500 and e.code!=429): raise
            time.sleep(min(90,int(e.headers.get("Retry-After","60")) if e.code==429 else 2**i))
    print("INPUT",hashlib.sha256(data).hexdigest(),repo,path)
    out.parent.mkdir(exist_ok=True,parents=True)
    out.write_bytes(data)
    return data.decode()

get("frameworks/native","libs/binder/ndk/include_platform/android/binder_manager.h",Path("platform/android/binder_manager.h"))
seen=set()
def visit(name):
    if name in seen:return
    seen.add(name)
    pkg=name.rsplit(".",1)[0]
    base,ver={"android.hardware.graphics.allocator":("graphics/allocator",2),
              "android.hardware.graphics.common":("graphics/common",5),
              "android.hardware.common":("common",2)}[pkg]
    rel=name.replace(".","/")+".aidl"
    data=get("hardware/interfaces",f"{base}/aidl/aidl_api/{pkg}/{ver}/{rel}",Path("api",rel))
    for dep in sorted(set(re.findall(r'\bandroid\.hardware\.[a-z.]+[A-Z]\w*',data))):
        visit(dep)
for t in ("AllocationResult","BufferDescriptorInfo"):
    visit("android.hardware.graphics.allocator."+t)

get("system/core","libvendorsupport/include_llndk/android/llndk-versioning.h",Path("platform/android/llndk-versioning.h"))

visit("android.hardware.graphics.allocator.IAllocator")
get("hardware/interfaces","graphics/allocator/aidl/aidl_api/android.hardware.graphics.allocator/2/.hash",Path("v2.hash"))
for f in ("cros_gralloc_driver.h","cros_gralloc_helpers.h","aidl/Allocator.cpp"):
    get("external/minigbm","cros_gralloc/"+f,Path("cros_gralloc",f))
for f in ("IMapper.hal","types.hal"):
    get("hardware/interfaces","graphics/mapper/4.0/"+f,Path("hardware/interfaces/graphics/mapper/4.0",f))

for v in ("1.0","1.1","1.2"):
    f="graphics/common/"+v+"/types.hal"
    get("hardware/interfaces",f,Path("hardware/interfaces",f))
for name in ("IBase","types"):
    f="base/1.0/"+name+".hal"
    get("system/libhidl","transport/"+f,Path("transport",f))

for name in ("graphics.allocator.AllocationError","graphics.common.BlendMode","graphics.common.Dataspace"):
    visit("android.hardware."+name)
for file in ("drv.h","cros_gralloc/cros_gralloc_buffer.h","cros_gralloc/cros_gralloc_handle.h","cros_gralloc/gralloc4/CrosGralloc4Utils.h"):
    get("external/minigbm",file,Path(file))
for repo,base,names in [
    ("system/libhidl","base/include","hidl/HidlSupport.h hidl/Status.h"),
    ("system/libhidl","transport/include","hidl/HidlTransportSupport.h"),
    ("frameworks/native","libs/binder/ndk/include_platform","android/binder_ibinder_platform.h"),
    ("system/libbase","include","android-base/logging.h"),
    ("system/logging","liblog/include","log/log.h"),
    ("system/core","libcutils/include","cutils/native_handle.h"),
    ("system/core","libutils/include","utils/Errors.h utils/RefBase.h utils/StrongPointer.h")]:
    for file in names.split():
        get(repo,base+"/"+file,Path("platform",file))

for file in sorted(Path("platform/utils").glob("*.h")):
    target=file.read_text().strip()
    if target=="../../binder/include/utils/"+file.name:
        get("system/core","libutils/binder/include/utils/"+file.name,file)
get("system/libhidl","base/include/hidl/HidlInternal.h",Path("platform/hidl/HidlInternal.h"))

for name in ("IServiceManager","IServiceNotification"):
    f="manager/1.0/"+name+".hal"
    get("system/libhidl","transport/"+f,Path("transport",f))

for file in sorted(Path("cros_gralloc").rglob("*.h")):
    for t in re.findall(r'include <aidl/android/hardware/graphics/common/(\w+)\.h>',file.read_text()):
        visit("android.hardware.graphics.common."+t)

for typ in ("ChromaSiting","Compression","Interlaced","PlaneLayoutComponentType","Rect","StandardMetadataType"):
    visit("android.hardware.graphics.common."+typ)
