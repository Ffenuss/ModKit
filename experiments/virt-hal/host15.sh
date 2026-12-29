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
