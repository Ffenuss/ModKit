set -euo pipefail
curl -fsSL --retry 2 https://docs.mesa3d.org/relnotes/24.1.7.html -o notes
grep -E 'mesa-24.1.7.tar.xz' notes
curl -fsSL --retry 2 https://archive.mesa3d.org/mesa-24.1.7.tar.xz -o release
sha256sum release
pin=$(grep 'mesa-24.1.7.tar.xz' notes | grep -Eo '[a-f0-9]{64}' | head -1)
echo "$pin  release" | sha256sum -c -
tar xf release
cd mesa-24.1.7
sha256sum docs/license.rst src/egl/drivers/dri2/platform_android.c
grep -nE 'kms_swrast|virtio_gpu' src/egl/drivers/dri2/platform_android.c
grep -n 'is_protected_content' src/gallium/frontends/dri/dri2.c
grep -E "android-|swrast" meson_options.txt | head -16