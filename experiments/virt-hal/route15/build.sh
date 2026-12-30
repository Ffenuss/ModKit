set -eu
base=https://android.googlesource.com/platform
curl -fsSL --retry 2 https://archive.mesa3d.org/mesa-24.1.7.tar.xz -o release
echo 'ecd2e7b1c73998f4103542f39c6b8c968d251637ccc8caa42641aecb86cd2566  release' | sha256sum -c -
mkdir mesa
tar xf release -C mesa --strip-components=1
cd mesa
sed -n '/^droid_open_device(/,/^}/p; /^droid_load_driver(/,/^}/p; /^droid_probe_device(/,/^}/p' src/egl/drivers/dri2/platform_android.c
grep -nE 'DRM_NODE|swrast|force_sw' src/egl/drivers/dri2/platform_android.c
grep -nE 'DRM_IOCTL|drmPrime|mmap' src/gallium/winsys/sw/kms-dri/kms_dri_sw_winsys.c || true
cd ..
git -c http.version=HTTP/1.1 init -q drm
git -c http.version=HTTP/1.1 -C drm fetch -q --depth 1 "$base/external/drm_hwcomposer" 6e158615ef02ea7b3da95ef8028ef3369125efca
git -C drm checkout -q FETCH_HEAD
grep -rinE 'headless|/dev/dri/card|ro.hardware|vendor.hwc' drm/{drm,hwc2_device,hwc3} | head -50 || true
