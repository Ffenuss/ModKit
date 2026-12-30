set -eu
base=https://android.googlesource.com/platform
curl -fsSL --retry 2 https://archive.mesa3d.org/mesa-24.1.7.tar.xz -o release
echo 'ecd2e7b1c73998f4103542f39c6b8c968d251637ccc8caa42641aecb86cd2566  release' | sha256sum -c -
mkdir mesa
tar xf release -C mesa --strip-components=1
cd mesa
sed -n '980,1185p' src/egl/drivers/dri2/platform_android.c
grep -nE 'Android|drmGetDevices|uevent|__ANDROID__' src/loader/loader.c
cd ..
git clone -q --depth=1 -b android-15.0.0_r1 "$base/external/libdrm" drm
git -C drm rev-parse HEAD
grep -n -E 'uevent|drmGetDevices2|drmParsePci|drmParseDevice' drm/xf86drm.c
git clone -q --depth=1 -b android-15.0.0_r1 "$base/system/sepolicy" se
git -C se grep -nE 'sysfs_(gpu|graphics)' -- public private vendor | head -45
