#!/usr/bin/env bash
set -euo pipefail
case "$1" in
  aarch64|x86_64) cpu=$1;;
  *) exit 2;;
esac
src=$(pwd)
mkdir "build-$cpu"
cd "build-$cpu"
root=$PWD
prefix=$root/deps
ndk="$ANDROID_HOME/ndk/27.2.12479018/toolchains/llvm/prebuilt/linux-x86_64/bin"
while read -r sha url; do
    file=${url##*/}
    curl --retry 2 -fsSL "$url" -o "$file"
    echo "$sha  $file" | sha256sum -c -
    tar xf "$file"
done < "$src/sources"
export CC=$ndk/$cpu-linux-android29-clang CXX=$ndk/$cpu-linux-android29-clang++
export AR=$ndk/llvm-ar RANLIB=$ndk/llvm-ranlib STRIP=$ndk/llvm-strip
export CFLAGS="-O2 -fPIC" CXXFLAGS="-O2 -fPIC"
mkdir -p "$prefix/lib/pkgconfig"
cat > "$prefix/lib/pkgconfig/zlib.pc" <<EOF
Name: zlib
Description: Android NDK system zlib
Version: $(awk '/^#define ZLIB_VERSION /{gsub(/"/,"",$3);print $3;exit}' "$ndk/../sysroot/usr/include/zlib.h")
Libs: -lz
EOF
export PKG_CONFIG_LIBDIR="$prefix/lib/pkgconfig" PKG_CONFIG_PATH=""
export PKG_CONFIG="pkg-config --static"
mkdir -p "$prefix/include"
(
  cd dtc-1.7.0/libfdt
  "$CC" -fPIC -O2 -I. -c fdt*.c
  "$AR" rcs "$prefix/lib/libfdt.a" fdt*.o
  cp fdt.h libfdt.h libfdt_env.h "$prefix/include/"
)
echo "NDK $cpu"
"$CC" -dumpmachine
for dep in libffi-3.4.6 pcre2-10.44; do
  (
    cd "$dep"
    opts=()
    if [[ "$dep" = pcre* ]]; then opts+=(--disable-pcre2grep --disable-pcre2test --disable-jit); fi
    ./configure --host="$cpu-linux-android" --build=x86_64-pc-linux-gnu --prefix="$prefix" --libdir="$prefix/lib" --disable-shared --enable-static "${opts[@]}" > configure.log || { tail -60 config.log; exit 1; }
    make -j3 install > compile.log
  )
done
cat > android.ini <<EOF
[binaries]
c = '$CC'
cpp = '$CXX'
ar = '$AR'
strip = '$STRIP'
pkg-config = ['pkg-config','--static']
[properties]
needs_exe_wrapper = true
pkg_config_libdir = '$prefix/lib/pkgconfig'
[host_machine]
system = 'android'
cpu_family = '$cpu'
cpu = '$cpu'
endian = 'little'
EOF
# GLib 2.82.5's upstream subprojects/proxy-libintl.wrap
intl=glib-2.82.5/subprojects/proxy-libintl
git clone -q --branch 0.4 --depth=1 https://github.com/frida/proxy-libintl.git "$intl"
test "$(git -C "$intl" rev-parse HEAD)" = c03e1a74b17fa7ec467e110130775409e4828a4c
meson setup glib-build glib-2.82.5 --prefix="$prefix" --libdir=lib --cross-file android.ini --wrap-mode=nodownload --default-library=static -Dauto_features=disabled -Dtests=false -Dnls=disabled -Dlibmount=disabled -Dselinux=disabled -Dintrospection=disabled
ninja -j3 -C glib-build install > glib.log || { grep -A6 '^FAILED:' glib.log; exit 1; }
pkg-config --static --modversion glib-2.0
mkdir qbuild
cd qbuild
../qemu-9.2.0/configure --cross-prefix="$ndk/llvm-" --cc="$CC" --cxx="$CXX" --host-cc=gcc --cpu="$cpu" --target-list=aarch64-softmmu --without-default-features --enable-system --enable-tcg --enable-fdt=system --disable-download --disable-werror --disable-docs --disable-tools --disable-user --disable-kvm --extra-cflags="-fPIC -I$prefix/include" --extra-ldflags="-L$prefix/lib -Wl,-z,max-page-size=16384"
ninja -C . -j3 qemu-system-aarch64 > compile.log || { grep -A9 '^FAILED:' compile.log; exit 1; }
"$ndk/llvm-readelf" -h -l -d qemu-system-aarch64 | grep -E 'Machine:|Requesting program interpreter|NEEDED'
