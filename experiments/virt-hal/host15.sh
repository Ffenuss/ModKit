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
for path in hardware/interfaces/common/support/NativeHandle.cpp hardware/interfaces/common/support/Android.bp prebuilts/clang/host/linux-x86/clang-r522817/include/c++/v1/__config_site external/libcxx/include/__config_site external/libcxx/include/__config_site.in; do
  case "$path" in
    prebuilts*) repo=prebuilts/clang/host/linux-x86;;
    *) repo=$(cut -d/ -f1-2 <<< "$path");;
  esac
  if curl -fsSL "https://android.googlesource.com/platform/$repo/+/refs/tags/android-15.0.0_r1/${path#"$repo"/}?format=TEXT" | base64 -d > checked; then
    echo GOT "$path"
    sha256sum checked
    grep -E 'ABI_NAMESPACE|ABI_VERSION|\.cpp|#include' checked | head -16 || true
  fi
done
