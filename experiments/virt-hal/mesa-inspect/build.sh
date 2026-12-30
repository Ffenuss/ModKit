set -eu
curl -fsSL https://archive.mesa3d.org/mesa-25.3.6.tar.xz -o release
echo '59217efeac3b64e7ced958324b9db7494f1e0741aeb22d780276514cc1b8f206  release' | sha256sum -c -
tar xf release
cd mesa-25.3.6
cat src/util/u_gralloc/meson.build
head -105 src/util/u_gralloc/u_gralloc_imapper5_api.cpp
grep -nE 'mapper|dep_android|libdrm.*version|drm.*[0-9]+' meson.build | head -45
grep -nE 'swrast|softpipe|android-|shared-glapi' meson.options
grep -nE 'swrast|virtio_gpu' src/egl/drivers/dri2/platform_android.c
grep -nE 'num_planes|numFds' src/util/u_gralloc/u_gralloc_fallback.c