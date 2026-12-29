set -euo pipefail
rev=86756f910f829bd2347dae22b33fda5158db464a
git init -q src
cd src
git remote add origin https://android.googlesource.com/platform/external/swiftshader
git -c protocol.version=2 fetch --depth=1 origin "$rev"
git checkout --detach FETCH_HEAD
test "$(git rev-parse HEAD)" = "$rev"
sha256sum LICENSE.txt src/Android.bp CMakeLists.txt
echo '3ddf9be5c28fe27dad143a5dc76eea25222ad1dd68934a047064e56ed2fa40c5  LICENSE.txt' | sha256sum -c -
ndk=$ANDROID_HOME/ndk/27.2.12479018
git grep -nE 'include .*<(hardware|system|sync|cutils|native|vulkan/vk_android|android/)' -- src/Vulkan src/Android src/Device | head -65
cat src/Vulkan/android_vk_swiftshader.lds
ls third_party
for repo in frameworks/native hardware/libhardware system/core system/logging system/libbase; do
  d=$PWD/../${repo##*/}
  git -c http.version=HTTP/1.1 clone --depth=1 -q --filter=blob:none --no-checkout -b android-15.0.0_r1 https://android.googlesource.com/platform/$repo "$d"
  git -C "$d" rev-parse HEAD
  git -C "$d" ls-tree -r --name-only HEAD | grep -E '/(hwvulkan|vk_android_native_buffer|gralloc1|graphics-base|native_handle|sync|vndk/hardware_buffer)\.h$' || true
done
git -C ../native checkout HEAD -- vulkan/include libs/nativewindow/include libs/arect/include
git -C ../libhardware checkout HEAD -- include include_all
git -C ../core checkout HEAD -- libsystem/include libcutils/include libsync/include
git -C ../logging checkout HEAD -- liblog/include
git -C ../libbase checkout HEAD -- include
sed -n '816,852p' CMakeLists.txt
grep -n -E 'LINUX|ANDROID|VULKAN_LINKER_FLAGS|OS_LIBS|export_map' src/Vulkan/CMakeLists.txt
ls ../core/libsystem/include/system
sed -i '843i elseif(ANDROID)\n    message(STATUS "Android platform HAL build")' CMakeLists.txt
cat >> CMakeLists.txt <<'EOF'
foreach(mod vk_system vk_device vk_pipeline vk_wsi vk_swiftshader)
 target_include_directories(${mod} PRIVATE ../native/vulkan/include ../native/libs/nativewindow/include ../native/libs/arect/include ../libhardware/include_all ../core/libsystem/include ../core/libcutils/include ../core/libsync/include ../logging/liblog/include ../libbase/include)
endforeach()
EOF
cmake -B out -G Ninja -DCMAKE_TOOLCHAIN_FILE="$ndk/build/cmake/android.toolchain.cmake" -DANDROID_ABI=arm64-v8a -DANDROID_PLATFORM=android-35 -DCMAKE_BUILD_TYPE=Release -DSWIFTSHADER_BUILD_TESTS=OFF -DSWIFTSHADER_BUILD_BENCHMARKS=OFF
ninja -C out -t targets all | grep VkGetProcAddress.cpp
ninja -C out -j3 -k4 $(ninja -C out -t targets all | awk -F: '/(VkGetProcAddress|libVulkan|VkImage|VkPhysicalDevice)\.cpp.o:/{print $1}') >build.log 2>&1 || { grep -E 'FAILED:|error:|In file included' build.log | tail -45; exit 1; }
ninja -C out -j3 vk_swiftshader >full.log 2>&1 || { tail -35 full.log | cut -c1-320; exit 1; }
