set -eu
base=https://android.googlesource.com/platform
git -c http.version=HTTP/1.1 clone -q --depth=1 -b android-15.0.0_r1 "$base/external/mesa3d" mesa
cd mesa
git rev-parse HEAD
cat VERSION
sha256sum src/egl/drivers/dri2/platform_android.c meson.build
grep -niE 'android|kms_swrast|softpipe|swrast' meson.build | head -80
grep -nEi 'swrast|dri2_load|driver_name|gralloc|native_handle|mapper|drm_fd' src/egl/drivers/dri2/platform_android.c | tail -65
git grep -nE 'softpipe|kms_swrast' -- src/gallium/targets/dri src/gallium/auxiliary/target-helpers src/gallium/winsys/sw/kms-dri | head -35
git grep -nE 'ANDROID|android' -- src/egl/meson.build src/util/meson.build src/loader/meson.build
cd ../../..
git grep 'external/mesa3d ' -- virt-* | head -12 || true
