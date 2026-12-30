set -eu
base=https://android.googlesource.com/platform
curl -fsSL --retry 2 https://archive.mesa3d.org/mesa-24.1.7.tar.xz -o release
echo 'ecd2e7b1c73998f4103542f39c6b8c968d251637ccc8caa42641aecb86cd2566  release' | sha256sum -c -
mkdir mesa
tar xf release -C mesa --strip-components=1
cd mesa
sed -n '65,152p' src/egl/drivers/dri2/platform_android.c
grep -nE 'numFds|fds|stride|format|basic_info' src/util/u_gralloc/u_gralloc_fallback.c | tail -54
grep -nE 'resource_from_handle|handle|displaytarget' src/gallium/drivers/softpipe/sp_texture.c | head -36
grep -nE 'from_handle|import|DRM_IOCTL|handle->' src/gallium/winsys/sw/kms-dri/kms_dri_sw_winsys.c | head -50
grep -nE 'dma_buf|from_handle' src/gallium/frontends/dri/dri2.c | head -36