set -eu
tag=android-15.0.0_r1
curl -fsSL "https://android.googlesource.com/platform/prebuilts/build-tools/+/refs/tags/$tag/linux-x86/bin/?format=JSON" | grep hidl || true
git -c http.version=HTTP/1.1 clone -q --depth 1 --branch "$tag" https://android.googlesource.com/platform/system/tools/hidl generator
cd generator
git rev-parse HEAD
ls
head -155 Android.bp
grep -h '^#include <' *.cpp *.h | sort -u
grep -n 'hidl_enum_values' *.cpp
exit 1
