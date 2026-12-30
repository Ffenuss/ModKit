set -eu
base=https://android.googlesource.com/platform
git -c http.version=HTTP/1.1 clone -q --depth=1 -b android-15.0.0_r1 "$base/external/mesa3d" mesa
cd mesa
git rev-parse HEAD
test "$(git rev-parse HEAD)" = 943e5e6813ddadf746cf4276c2593079a0cfd8f8
sha256sum docs/license.rst src/egl/drivers/dri2/platform_android.c
sed -n '1697,1719p' meson.build
sed -n '977,1014p' src/egl/drivers/dri2/platform_android.c
grep -nE 'dlopen|hw_get|perform|gralloc' src/util/u_gralloc/u_gralloc_fallback.c | head -25
cd ..
export GIT_CONFIG_COUNT=1 GIT_CONFIG_KEY_0=http.version GIT_CONFIG_VALUE_0=HTTP/1.1
while read -r repo pin; do
  dest=${repo##*/}
  case "$repo" in
    frameworks/native) dirs='libs/nativewindow/include libs/arect/include libs/nativebase/include libs/nativedisplay/include' ;;
    system/core) dirs='libsystem/include libsync/include libcutils/include libutils/include' ;;
    system/logging) dirs=liblog/include ;;
    hardware/libhardware) dirs=include_all ;;
    external/libdrm) dirs=include ;;
    *) continue ;;
  esac
  git clone -q --depth 1 --filter=blob:none --no-checkout -b android-15.0.0_r1 "$base/$repo" "$dest"
  test "$(git -C "$dest" rev-parse HEAD)" = "$pin"
  git -C "$dest" sparse-checkout set $dirs
  git -C "$dest" checkout -q HEAD
done < ../composer.lock
bash ../archives.sh >archive.log
bash ../reference.sh >ref.log
ndk=$ANDROID_HOME/ndk/27.2.12479018/toolchains/llvm/prebuilt/linux-x86_64/bin
mkdir pc package
incs=""
for d in core/*/include native/libs/*/include logging/liblog/include libhardware/include_all libdrm libdrm/include/drm;do incs="$incs -I$PWD/$d";done
for name in cutils hardware log sync nativewindow libdrm;do
 lib=lib${name#lib}
 so=$(find ref/vendor/lib64 ref/system/system/lib64 -maxdepth 1 -type f -name "$lib.so" | head -1)
 test -s "$so" || { echo "Missing $lib"; exit 1; }
 sha256sum "$so"
 ver=35
 if test "$name" = libdrm; then ver=$(sed -n "s/.*version : '\([0-9.]*\)'.*/\1/p" libdrm/meson.build | head -1); test -n "$ver";fi
 printf 'Name: %s\nDescription: pinned SDK Android 15\nVersion: %s\nLibs: %s\nCflags: %s\n' "$name" "$ver" "$PWD/$so" "$incs" >pc/$name.pc
done
cat >cross <<EOF
[binaries]
c='$ndk/aarch64-linux-android35-clang'
cpp='$ndk/aarch64-linux-android35-clang++'
ar='$ndk/llvm-ar'
strip='$ndk/llvm-strip'
pkg-config='pkg-config'
[properties]
pkg_config_libdir='$PWD/pc'
needs_exe_wrapper=true
[host_machine]
system='android'
cpu_family='aarch64'
cpu='armv8-a'
endian='little'
[built-in options]
cpp_link_args=['-static-libstdc++']
EOF
grep -nE 'DRI_DRIVER|dri-drivers-path|with_dri|with_gallium_drisw_kms' mesa/meson.build | tail -22
# Android fork gates the shared NIR/GLSL generator on Vulkan only.
# Gallium also consumes ir_expression_operation_h and builtin_types_h.
grep -n 'with_vk_compiler' mesa/meson.build
sed -i 's/^if with_vk_compiler$/if with_vk_compiler or with_gallium/' mesa/src/meson.build
git -C mesa diff
meson setup out mesa --cross-file cross --wrap-mode=nodownload --buildtype=release -Dplatforms=android -Dplatform-sdk-version=35 -Dandroid-stub=false -Dandroid-libbacktrace=disabled -Dgallium-drivers=swrast -Dvulkan-drivers= -Dllvm=disabled -Dglx=disabled -Dgbm=disabled -Dopengl=true -Degl=enabled -Dgles1=enabled -Dgles2=enabled -Dshared-glapi=enabled -Dbuild-tests=false -Dprefix=/vendor -Dlibdir=lib64 -Dzstd=disabled
ninja -C out -j4 -k4 >build.log 2>&1 || { grep -E 'FAILED:|error:|undefined symbol' build.log | cut -c1-230 | head -40; exit 1; }
DESTDIR="$PWD/pkg" ninja -C out install >install.log
find pkg/vendor/lib64 -name '*.so*' -ls
for entry in egl/libEGL_mesa.so:libEGL.so egl/libGLESv1_CM_mesa.so:libGLESv1_CM.so egl/libGLESv2_mesa.so:libGLESv2.so dri/kms_swrast_dri.so:dri/kms_swrast_dri.so libglapi.so:libglapi.so;do
 dst=package/${entry%:*}
 mkdir -p "$(dirname "$dst")"
 "$ndk/llvm-strip" -o "$dst" "pkg/vendor/lib64/${entry#*:}"
 readelf -hd "$dst" | grep -E 'AArch64|SONAME|NEEDED'
 sha256sum "$dst"
done
readelf --dyn-syms -W package/dri/kms_swrast_dri.so | grep __driDriverGetExtensions_kms_swrast
cp mesa/docs/license.rst package/
