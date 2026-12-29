# SPDX-License-Identifier: MIT
from discover import *
import zipfile
tag="refs/tags/android-15.0.0_r1"
drm="6e158615ef02ea7b3da95ef8028ef3369125efca"
def show(item):
    repo,ref,path=item
    if path.endswith('/'):
        inspect(item)
        return
    link=f"https://android.googlesource.com/{repo}/+/{ref}/{path}?format=TEXT"
    try:
        data=base64.b64decode(read(link),validate=True)
        lines=data.decode().splitlines()
        print("PIN",hashlib.sha256(data).hexdigest(),repo,ref,path)
        print("INFO",path," | ".join(l.strip() for l in lines if re.search(r'^#include|name: "|composer3-V|allocator-V|mapper@|libbinder_ndk|vintf_fragments|SPDX-license|<hal |<version>|<fqname>|shared_libs|srcs:|^service |libimapper|libdrm|libhardware|mapper\.',l))[:1700])
    except Exception as e: print("MISS",path,e)
if __name__=="__main__":
    for repo,ref,paths in [
        ("platform/external/drm_hwcomposer",drm,["hwc3/service.cpp","hwc3/hwc3-drm.rc","hwc3/hwc3-drm.xml","Android.bp"]),
        ("platform/external/minigbm",tag,["cros_gralloc/mapper_stablec/","cros_gralloc/mapper_stablec/Android.bp","cros_gralloc/aidl/Main.cpp","cros_gralloc/aidl/allocator.xml","cros_gralloc/aidl/allocator.rc","cros_gralloc/aidl/Android.bp"]),
        ("platform/hardware/interfaces",tag,["graphics/mapper/stable-c/","graphics/mapper/stable-c/Android.bp","graphics/mapper/stable-c/include/android/hardware/graphics/mapper/IMapper.h","graphics/mapper/stable-c/include/android/hardware/graphics/mapper/","graphics/mapper/stable-c/implutils/"]) ]:
        for path in paths:show((repo,ref,path))
