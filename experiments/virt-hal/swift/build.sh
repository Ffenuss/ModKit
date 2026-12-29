set -euo pipefail
rev=86756f910f829bd2347dae22b33fda5158db464a
git init -q src
cd src
git remote add origin https://android.googlesource.com/platform/external/swiftshader
git -c protocol.version=2 fetch --depth=1 origin "$rev"
git checkout --detach FETCH_HEAD
test "$(git rev-parse HEAD)" = "$rev"
sha256sum LICENSE.txt src/Android.bp CMakeLists.txt
head -10 LICENSE.txt
grep -nE 'vulkan|shared_libs|static_libs|name:|libhardware|libsync|libnative|libgralloc' src/Android.bp | head -95
grep -nEi 'android|llvm_version|REACTOR_BACKEND|SWIFTSHADER_BUILD' CMakeLists.txt | head -80
git grep -nE 'hardware/|cutils/|system/graphics|sync/sync|nativewindow/|gralloctypes|android/hardware_buffer|HAL_MODULE_INFO' -- src/Vulkan src/WSI src/Device | head -70
ls third_party
