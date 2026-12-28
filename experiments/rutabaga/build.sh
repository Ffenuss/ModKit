#!/usr/bin/env bash
set -euo pipefail
cpu=$1
abi=arm64-v8a
[[ $cpu != x86_64 ]] || abi=x86_64
rev=481477db08f02c1067011393c43551ee469a5eee
git init -q source
git -C source fetch --depth=1 https://github.com/magma-gpu/rutabaga_gfx.git "$rev"
git -C source checkout --detach FETCH_HEAD
test "$(git -C source rev-parse HEAD)" = "$rev"
sha256sum source/LICENSE source/ffi/src/include/rutabaga_gfx_ffi.h
ndk="$ANDROID_HOME/ndk/27.2.12479018/toolchains/llvm/prebuilt/linux-x86_64/bin"
target=$cpu-linux-android
rustup toolchain install 1.94.0 --profile minimal --target "$target"
export RUSTFLAGS="-C linker=$ndk/${target}30-clang -C link-arg=-Wl,-z,max-page-size=16384"
export GFXSTREAM_PATH="$PWD/../gfx/build"
(
    cd source
    # Cargo/NDK has no AOSP Soong nativewindow crate. Use upstream
    # unsupported-AHB branches and system memory only for this probe.
    sed -i 's/target_os = "android"/any()/g' src/gfxstream.rs src/rutabaga_gralloc/{ahb,gralloc,formats}.rs
    git diff --stat
    if [ -f ../Cargo.lock ]; then cp ../Cargo.lock .; else cargo +1.94.0 generate-lockfile; fi
    echo 'cf9fe44114b9ba414d718cb506417e637d7825001f5932819a49f89b71c09dac  Cargo.lock' | sha256sum -c -
    cargo +1.94.0 check --locked --target "$target" -p rutabaga_gfx_ffi --features gfxstream
)
(cd ../gfx && bash backend.sh "$abi")
(cd source && cargo +1.94.0 rustc --lib --locked --release --target "$target" -p rutabaga_gfx_ffi --features gfxstream -- -C link-arg=-Wl,-soname,librutabaga_gfx_ffi.so)
mkdir libs
cp source/target/$target/release/librutabaga_gfx_ffi.so ../gfx/build/libgfxstream_backend.so libs/
sha256sum libs/*
"$ndk/llvm-readelf" -d libs/librutabaga_gfx_ffi.so | grep NEEDED
export RUTA="$PWD"
cd ../qemu
python3 - <<'PY'
from pathlib import Path
patch="""cp "$RUTA"/libs/*.so "$prefix/lib/"
mkdir -p "$prefix/include/rutabaga_gfx"
cp "$RUTA"/source/ffi/src/include/rutabaga_gfx_ffi.h "$prefix/include/rutabaga_gfx/"
cat > "$prefix/lib/pkgconfig/rutabaga_gfx_ffi.pc" <<EOF
Name: rutabaga_gfx_ffi
Description: Android NDK Rutabaga
Version: 0.1.90
Libs: -L$prefix/lib -lrutabaga_gfx_ffi -lgfxstream_backend
Cflags: -I$prefix/include
EOF
"""
s=Path('build.sh').read_text().replace('linux-android29-clang','linux-android30-clang')
Path('gpu.sh').write_text(s.replace('mkdir qbuild',patch+'mkdir qbuild').replace('--enable-system ','--enable-system --enable-rutabaga-gfx '))
PY
bash gpu.sh "$cpu"
sha256sum "build-$cpu/qbuild/qemu-system-aarch64"
"$ndk/llvm-readelf" -d "build-$cpu/qbuild/qemu-system-aarch64" | grep -F 'Shared library: [librutabaga_gfx_ffi.so]'
