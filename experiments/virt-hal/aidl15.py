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
            if i==3 or e.code<500: raise
            time.sleep(2**i)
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

for repo,base in [("frameworks/native","libs/binder/ndk/include_platform"),("system/core","libsystem/include"),("frameworks/native","libs/binder/ndk/include_ndk"),("frameworks/native","libs/binder/ndk/include_cpp"),("bionic","libc/platform"),("frameworks/native","include"),("system/core","libcutils/include"),("frameworks/native","libs/binder/ndk/include_llndk")]:
    try:
        get(repo,base+"/android/llndk-versioning.h",Path("platform/android/llndk-versioning.h"))
        break
    except urllib.error.HTTPError as e:
        if e.code!=404:raise
else:raise RuntimeError("Missing LLNDK headers")
