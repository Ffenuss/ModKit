set -euo pipefail
url=https://android.googlesource.com/platform/prebuilts/build-tools/+/refs/tags/android-15.0.0_r1/linux-x86
curl -fsSL --retry 3 "$url/bin/hidl-gen?format=TEXT" | base64 -d > hidl-gen
sha256sum hidl-gen
file hidl-gen
readelf -d hidl-gen | grep NEEDED || true
mkdir hostlib
curl -fsSL --retry 3 "$url/lib64/libc++.so?format=TEXT" | base64 -d > hostlib/libc++.so
sha256sum hostlib/libc++.so
file hostlib/libc++.so
echo 'df3a902b34a19f63110e70c5d119ed5f46012bcdd075542fbaea3d43238c2c3e  hidl-gen
dbf10d96b476657061e5d3e10920becd9edfda858bcf101dccfeca092cbce84d  hostlib/libc++.so' | sha256sum -c -
chmod +x hidl-gen
git -c http.version=HTTP/1.1 clone --depth 1 -q -b android-15.0.0_r1 https://android.googlesource.com/platform/external/minigbm gbm
git -C gbm rev-parse HEAD
test "$(git -C gbm rev-parse HEAD)" = 4af8e07acaa379aea2c32e1d02ae709642056efe
find gbm/cros_gralloc -type f | sort
head -140 gbm/Android.bp
grep -C8 backend_mock gbm/drv.c
fetch() {
 curl -fsSL --retry 3 "https://android.googlesource.com/platform/$1/+/refs/tags/android-15.0.0_r1/$2?format=TEXT" | base64 -d > "$3"
 echo "$4  $3" | sha256sum -c -
}
mkdir site
fetch hardware/interfaces common/support/NativeHandle.cpp NativeHandle.cpp a571bf181d65f710d449a6605a129215f3575add52b47ddbd555cd3fcff2e763
fetch prebuilts/clang/host/linux-x86 clang-r522817/include/c++/v1/__config_site site/__config_site 0abe5dbd76f116330d3ac6569d40bbb9bcabd41b2cfb2bc374a89bf16bd66859
fetch prebuilts/clang/host/linux-x86 clang-r522817/include/x86_64-unknown-linux-gnu/c++/v1/__config_site site/__config_site f5ffe3b09de60442dd928301ad6c104111f72f7532ddc166d33dd4db0ded2dc3
cat site/__config_site
python3 - <<'PY'
from pathlib import Path
import re
p=Path("gbm/drv.c")
s,n=re.subn(r'&backend_vkms,\s*&backend_mock', '&backend_vkms', p.read_text())
assert n==1 and '&backend_virtgpu' in s
p.write_text(s)
PY
git -C gbm diff

dir=gbm/cros_gralloc/mapper_stablec
ls "$dir"
cat "$dir/Android.bp"
grep -E '^#include|AIMapper|ANDROID_HAL' "$dir"/*cpp
git -c http.version=HTTP/1.1 clone --depth 1 --filter=blob:none --sparse -q -b android-15.0.0_r1 https://android.googlesource.com/platform/hardware/interfaces hal-src
git -C hal-src sparse-checkout set graphics/mapper/stable-c
git -C hal-src rev-parse HEAD
test "$(git -C hal-src rev-parse HEAD)" = 488942f82bd1bc9ad1cb65a02c71421dc3a6a3d6
cat hal-src/graphics/mapper/stable-c/imapper.map.txt
grep '^#include' hal-src/graphics/mapper/stable-c/implutils/include/android/hardware/graphics/mapper/utils/*.h | cut -d: -f2 | sort -u
ls /dev/dri /dev/dma_heap || true
curl -fsSL --retry 3 'https://android.googlesource.com/platform/system/libbase/+/refs/tags/android-15.0.0_r1/include/android-base/unique_fd.h?format=TEXT' | base64 -d >unique_fd.h
sha256sum unique_fd.h
echo '670ee4419c5f8768121fc8dbcffa88b861e05a5a6e5adfb96dec0746e8c5db84  unique_fd.h' | sha256sum -c -
if [[ ${HAL_SOURCE_ONLY:-0} == 1 ]]; then exit 0; fi
uname -m
ls -l /dev/dma_heap/system /dev/dri/card0
readlink -f /sys/class/drm/card0/device/driver || true
cc -Wall -Werror heap.c -o heap
./heap || test $? = 77
