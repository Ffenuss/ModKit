set -eu
curl -fsSL https://archive.mesa3d.org/mesa-25.3.6.tar.xz -o release
echo '59217efeac3b64e7ced958324b9db7494f1e0741aeb22d780276514cc1b8f206  release' | sha256sum -c -
tar xf release
cd mesa-25.3.6
p=src/util/u_gralloc/u_gralloc_fallback.c
sha256sum "$p"
sed -n '23,56p;103,154p' "$p"
head -25 "$p"
grep -nE 'numFds|fds\[' src/util/u_gralloc/u_gralloc_imapper5_api.cpp