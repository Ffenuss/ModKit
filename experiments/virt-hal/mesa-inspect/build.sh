set -eu
base=https://android.googlesource.com/platform
curl -fsSL --retry 2 https://archive.mesa3d.org/mesa-24.1.7.tar.xz -o release
echo 'ecd2e7b1c73998f4103542f39c6b8c968d251637ccc8caa42641aecb86cd2566  release' | sha256sum -c -
mkdir mesa
tar xf release -C mesa --strip-components=1
cd mesa
sed -n '103,157p' src/util/u_gralloc/u_gralloc_fallback.c
sed -n '48,87p' src/egl/drivers/dri2/platform_android.c
grep -nE 'num_fds|num_planes|create_image_from_dma_bufs|is_format_supported|modifier' src/gallium/frontends/dri/dri2.c | sed -n '1,64p'
grep -nE 'image|dmabuf|DMA_BUF' src/gallium/frontends/dri/drisw.c | head -42
cd ..
for release in 25.3.6 26.0.0; do
  if curl -fsSL "https://docs.mesa3d.org/relnotes/$release.html" -o notes; then
   pin=$(grep "mesa-$release.tar.xz" notes | grep -Eo '[a-f0-9]{64}' | head -1)
   curl -fsSL "https://archive.mesa3d.org/mesa-$release.tar.xz" -o check.tar.xz
   echo "$pin  check.tar.xz" | sha256sum -c -
   echo "$release $pin"
   tar tf check.tar.xz | grep 'u_gralloc' | head -20
   break
  fi
done