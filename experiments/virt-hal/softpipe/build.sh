set -eu
base=https://android.googlesource.com/platform
git -c http.version=HTTP/1.1 clone -q --depth=1 -b android-15.0.0_r1 "$base/external/mesa3d" mesa
cd mesa
git rev-parse HEAD
test "$(git rev-parse HEAD)" = 943e5e6813ddadf746cf4276c2593079a0cfd8f8
sed -n '907,924p' meson.build
cat src/util/u_gralloc/meson.build
grep -n 'U_GRALLOC_TYPE' src/util/u_gralloc/u_gralloc.c
grep -nE 'Android|android|with_gallium_drisw_kms|with_gallium_softpipe' meson.build | grep -E 'kms|softpipe|version|strict'
git grep -hE '#\s*include <(cutils|system/|hardware/|sync/|android/|nativewindow|utils/|vndk|log/)' -- src/egl/drivers/dri2/platform_android.c src/util/u_gralloc src/loader src/util/u_debug_stack_android.cpp | sort -u
grep -nE 'android|swrast|softpipe' meson_options.txt | head -45
ls docs/license*
cat ../..//composer.lock | head -18
