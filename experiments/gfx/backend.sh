#!/usr/bin/env bash
set -euo pipefail
rev=f2a035a1d2cbc05f77c235b4ea6654f0c2610ae5
git init -q gfxstream
git -C gfxstream fetch --depth=1 https://github.com/google/gfxstream.git "$rev"
git -C gfxstream checkout --detach FETCH_HEAD
test "$(git -C gfxstream rev-parse HEAD)" = "$rev"
sha256sum gfxstream/LICENSE gfxstream/CMakeLists.txt
if [[ ${UPSTREAM_ONLY:-0} != 1 ]]; then
    mkdir -p headers/cutils
    curl -fsSL --retry 2 https://raw.githubusercontent.com/aosp-mirror/platform_system_core/android-15.0.0_r1/libcutils/include/cutils/native_handle.h -o headers/cutils/native_handle.h
    test "$(git hash-object headers/cutils/native_handle.h)" = e46e7cdb54e498ddb17be5cbcf0fa62622552bec
    sha256sum headers/cutils/native_handle.h
    python3 android-egl.py
fi
ndk=$ANDROID_HOME/ndk/27.2.12479018
cmake -S gfxstream -B build -G Ninja -DCMAKE_TOOLCHAIN_FILE="$ndk/build/cmake/android.toolchain.cmake" -DANDROID_ABI="$1" -DANDROID_PLATFORM=android-29 -DCMAKE_BUILD_TYPE=Release -DFETCHCONTENT_FULLY_DISCONNECTED=ON -DBUILD_STANDALONE=ON
ninja -C build -j3 -k 4 gfxstream_backend > backend.log || { grep -E 'FAILED:|error:|undefined reference|undefined symbol|unable to find library' backend.log | head -40; exit 1; }
find build -name '*backend*.so' -exec sha256sum {} \;

so=build/libgfxstream_backend.so
test -s "$so"
"$ndk/toolchains/llvm/prebuilt/linux-x86_64/bin/llvm-readelf" -d "$so" | grep NEEDED
"$ndk/toolchains/llvm/prebuilt/linux-x86_64/bin/llvm-nm" -D --defined-only "$so" | grep -E 'stream_renderer_|gfxstream_backend_'
