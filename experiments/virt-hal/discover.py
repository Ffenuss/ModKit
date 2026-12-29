# SPDX-License-Identifier: MIT
import hashlib,base64,concurrent.futures,json,urllib.request,urllib.error,re
from pathlib import Path

def read(url):
    with urllib.request.urlopen(url,timeout=18) as r:
        return r.read(2**22)

def inspect(item):
    repo,rev,file=item
    root=f"https://android.googlesource.com/{repo}/+/{rev}/{file}"
    try:
        if file.endswith("/") or not file:
            names=[e["name"] for e in json.loads(read(root+"?format=JSON").split(b"\n",1)[1])["entries"]]
            print("TREE",repo,rev,file,names[:65])
            return
        data=base64.b64decode(read(root+"?format=TEXT"),validate=True)
        print("SHA",hashlib.sha256(data).hexdigest(),repo,rev,file)
        s=data.decode()
        if file.endswith("bp"):
            print("MODULES",repo,rev,file,[l.strip() for l in s.splitlines() if re.search('name: |composer3-V|allocator-V|mapper@|mapper-v|libbinder_ndk|vintf_fragments|SPDX-license',l)][:48])
        if file.endswith("xml"):print("XML",file,s[s.find("<manifest"):][:600])
    except Exception as e: print("MISS",repo,rev,file,str(e)[:70])

def ci(item):
    base,path=item
    try:
        with urllib.request.urlopen(base+"/raw/"+path,timeout=18) as r:
            prefix=r.read(300)
            print("CI",base,path,r.status,r.headers.get("Content-Length"),r.headers.get("Content-Type"),prefix[:42])
    except Exception as e:print("NO_CI",base,path,str(e)[:80])
if __name__=="__main__":
    t="refs/tags/android-15.0.0_r1"
    drm="platform/external/drm_hwcomposer"
    gbm="platform/external/minigbm"
    rev="6e158615ef02ea7b3da95ef8028ef3369125efca"
    tasks=[(drm,rev,n) for n in ["Android.bp","hwc3/","hwc3/hwc3-drm.xml","NOTICE"]]
    tasks+=[(gbm,t,n) for n in ["cros_gralloc/","cros_gralloc/aidl/","cros_gralloc/aidl/Android.bp","cros_gralloc/mapper4/Android.bp","cros_gralloc/mapper5/Android.bp","LICENSE"]]
    tasks+=[(repo,"refs/tags/android-15.0.0_r32",n) for repo,n in [(drm,"Android.bp"),(gbm,"cros_gralloc/aidl/Android.bp")]]
    tasks+=[("platform/hardware/interfaces",t,n) for n in ["graphics/composer/aidl/Android.bp","graphics/allocator/aidl/Android.bp","graphics/mapper/stable-c/Android.bp"]]
    builds=[("https://ci.android.com/builds/branches/"+b+"/targets/"+target+"/latest","BUILD_INFO") for b in ["aosp-android15-release","aosp-android15-qpr2-release","aosp-android15-qpr1-release"] for target in ["aosp_cf_x86_64_phone-userdebug","aosp_cf_x86_64_only_phone-userdebug","aosp_cf_arm64_only_phone-userdebug","aosp_arm64-userdebug"]]
    builds+=[("https://ci.android.com/builds/submitted/17174557/"+target+"/latest","otatools.zip") for target in ["aosp_cf_x86_64_only_phone-userdebug","aosp_cf_arm64_only_phone-userdebug"]]
    with concurrent.futures.ThreadPoolExecutor(4) as pool:
        list(pool.map(inspect,tasks))
        list(pool.map(ci,builds))
