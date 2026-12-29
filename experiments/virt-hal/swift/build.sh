set -euo pipefail
rev=86756f910f829bd2347dae22b33fda5158db464a
git init -q src
cd src
git remote add origin https://android.googlesource.com/platform/external/swiftshader
git -c protocol.version=2 fetch --depth=1 origin "$rev"
git checkout --detach FETCH_HEAD
test "$(git rev-parse HEAD)" = "$rev"
sha256sum LICENSE.txt src/Android.bp CMakeLists.txt
sed -n '65,156p;260,286p' src/Android.bp
sed -n '15,29p;765,778p' src/Vulkan/VkGetProcAddress.cpp
git grep -nE 'ANDROID_NDK_BUILD|__ANDROID__' -- src/Vulkan | head -40
cat src/Vulkan/CMakeLists.txt | tail -105
cd ../..
ls *.sh
git grep -nE 'hwvulkan|libhardware/include|libnativewindow/include|libsync/include' -- '*.sh' | head -35 || true
