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
case "$repo" in
 frameworks/native) pin=f7274fca5e36082674740bc6c976f73c4578d009;;
 hardware/libhardware) pin=58faa60aadb6e17fc0af9b0e5246a09ec046ec96;;
 system/core) pin=fc7bc8c4bfb4c6095e34ea784509dae56f25b486;;
 system/logging) pin=54d3fa266d2123c0b076c646fae60d049311052a;;
 system/libbase) pin=68f963c62f7fddc70c34df141d943ae0f7631020;;
esac
test "$(git -C "$d" rev-parse HEAD)" = "$pin"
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
sed -i '843i elseif(ANDROID)\n    target_compile_definitions(vk_base INTERFACE VK_USE_PLATFORM_ANDROID_KHR SWIFTSHADER_EXTERNAL_MEMORY_ANDROID_HARDWARE_BUFFER=1)' CMakeLists.txt
sed -i 's/^elseif(FUCHSIA)$/elseif(FUCHSIA OR ANDROID)/;s@^set_shared_library_export_map(vk_swiftshader .*)@target_link_options(vk_swiftshader PRIVATE "-Wl,--version-script=${CMAKE_CURRENT_SOURCE_DIR}/android_vk_swiftshader.lds" "-Wl,-Bsymbolic" "-Wl,--no-undefined")@' src/Vulkan/CMakeLists.txt
sed -i 's/-DANDROID_NDK_BUILD/-D_GNU_SOURCE/' CMakeLists.txt
# This test build logs only successful counts at the original API return.
python3 - <<'PY'
from pathlib import Path
import re
p=Path('src/Vulkan/libVulkan.cpp')
s=p.read_text()
m=re.search(r'VKAPI_CALL vkEnumeratePhysicalDevices\s*\([^)]*\)\s*\{[^}]*',s)
if not m: raise ValueError('unexpected Vulkan declaration')
end=s.index('\n}',m.start())
body=s[m.start():end]
print(body)
call='vk::Cast(instance)->getPhysicalDevices(pPhysicalDeviceCount, pPhysicalDevices);'
assert body.count('return '+call)==1
body=body.replace('return '+call, 'const VkResult measured = '+call+'''
    if (measured == VK_SUCCESS)
        __android_log_print(ANDROID_LOG_INFO, "PastelProbe", "vkEnumeratePhysicalDevices success count=%u list=%d", *pPhysicalDeviceCount, pPhysicalDevices != nullptr);
    return measured;''')
p.write_text(s[:m.start()]+body+s[end:])
PY
git diff -- src/Vulkan/libVulkan.cpp
python3 src/commit_id.py gen "$PWD/src/Vulkan/commit.h"
git grep -n SWIFTSHADER_EXTERNAL_MEMORY_ANDROID_HARDWARE_BUFFER -- '*.bp' || true
grep -B6 'exportAndroidHardwareBuffer' src/Vulkan/VkDeviceMemory.hpp
grep -nEi 'EXTERNAL|ANDROID' src/Vulkan/VkConfig.hpp
cat >> CMakeLists.txt <<'EOF'
set_target_properties(vk_swiftshader PROPERTIES PREFIX "" OUTPUT_NAME vulkan.pastel)
target_sources(vk_swiftshader PRIVATE src/Vulkan/VkDeviceMemoryExternalAndroid.cpp)
target_link_libraries(vk_swiftshader PRIVATE log ${CMAKE_SOURCE_DIR}/../ref/system/system/lib64/libnativewindow.so ${CMAKE_SOURCE_DIR}/../ref/system/system/lib64/libsync.so)
foreach(mod vk_system vk_device vk_pipeline vk_wsi vk_swiftshader)
 target_compile_options(${mod} PRIVATE -Wno-missing-field-initializers)
 target_include_directories(${mod} PRIVATE ../native/vulkan/include ../native/libs/nativewindow/include ../native/libs/arect/include ../libhardware/include_all ../core/libsystem/include ../core/libcutils/include ../core/libsync/include ../logging/liblog/include ../libbase/include)
endforeach()
EOF
ls src/Vulkan/*Android*
(
cd ..
sudo apt-get update -qq
sudo apt-get install -y erofs-utils fdisk
bash ../archives.sh
bash ../reference.sh
for so in ref/system/system/lib64/lib{nativewindow,sync}.so; do
 sha256sum "$so"
 readelf -Ws "$so" | grep -E 'AHardwareBuffer_createFromHandle|sync_wait' || true
done
)
cmake -B out -G Ninja -DCMAKE_TOOLCHAIN_FILE="$ndk/build/cmake/android.toolchain.cmake" -DANDROID_ABI=arm64-v8a -DANDROID_PLATFORM=android-35 -DCMAKE_BUILD_TYPE=Release -DCMAKE_CXX_FLAGS_RELEASE='-O1 -DNDEBUG' -DSWIFTSHADER_BUILD_TESTS=OFF -DSWIFTSHADER_BUILD_BENCHMARKS=OFF
ninja -C out -t targets all | grep VkGetProcAddress.cpp
ninja -C out -j3 -k4 $(ninja -C out -t targets all | awk -F: '/(VkGetProcAddress|libVulkan|VkImage|VkPhysicalDevice)\.cpp.o:/{print $1}') >build.log 2>&1 || { grep -E 'FAILED:|error:|In file included' build.log | tail -45; exit 1; }
find out -name 'Vk*.o' -exec sha256sum {} +
ninja -C out -j4 -k5 $(ninja -C out -t targets all | awk -F: '/^src\/(Vulkan|Device|WSI)\/.*cpp.o:/{print $1}') >stage.log 2>&1 || { grep -E 'FAILED:|error:' stage.log | tail -30; exit 1; }
ninja -C out -j4 -k5 vk_swiftshader >full.log 2>&1 || { grep -E 'FAILED:|error:|undefined symbol|fatal:' full.log | tail -35 | cut -c1-320; exit 1; }

so=$(find out -name vulkan.pastel.so | head -1)
sha256sum "$so"
readelf -hWd "$so" | grep -E 'AArch64|NEEDED|SONAME'
readelf --dyn-syms --wide "$so" | grep ' HMI'

"$ndk/toolchains/llvm/prebuilt/linux-x86_64/bin/llvm-strip" -o ../vulkan.pastel.so "$so"
sha256sum ../vulkan.pastel.so
readelf --dyn-syms --wide ../vulkan.pastel.so | grep -E ' HMI|sync_wait|AHardwareBuffer_createFromHandle'

if readelf -d "$so" | grep -F '[libandroid.so]'; then exit 1; fi
