set -euo pipefail
export GIT_CONFIG_COUNT=1 GIT_CONFIG_KEY_0=http.version GIT_CONFIG_VALUE_0=HTTP/1.1
tag=android-15.0.0_r1
base=https://android.googlesource.com/platform
git init -q drm
git -C drm fetch -q --depth 1 "$base/external/drm_hwcomposer" 6e158615ef02ea7b3da95ef8028ef3369125efca
git -C drm checkout -q FETCH_HEAD
HAL_SOURCE_ONLY=1 bash host15.sh
git -C hal-src sparse-checkout set graphics common
clone() {
 local repo=$1 dst=$2
 shift 2
 git clone -q --depth 1 --filter=blob:none --sparse -b "$tag" "$base/$repo" "$dst"
 git -C "$dst" sparse-checkout set "$@"
 grep -Fx "$repo $(git -C "$dst" rev-parse HEAD)" composer.lock
}
clone system/core core libutils libcutils libsystem libsync libvendorsupport
clone system/libbase libbase include
clone system/logging logging liblog
clone hardware/libhardware hardware include_all
clone external/libdrm libdrm include android
clone frameworks/native native libs
clone system/libhidl hidl base transport
clone system/libfmq fmq base include
clone system/libhwbinder hwb include

ndk="$ANDROID_HOME/ndk/27.2.12479018"
aidl="$ANDROID_HOME/build-tools/35.0.0/aidl"
"$ANDROID_HOME/cmdline-tools/latest/bin/sdkmanager" "build-tools;35.0.0" "ndk;27.2.12479018" >/dev/null
echo "9f66f710d044e7b8539441d75a34a873445f6e803c6377f15dda1377495172e6  $aidl" | sha256sum -c -
mkdir api hdr gen
for path in common/aidl/aidl_api/android.hardware.common/2 graphics/common/aidl/aidl_api/android.hardware.graphics.common/5 graphics/composer/aidl/aidl_api/android.hardware.graphics.composer3/3 graphics/allocator/aidl/aidl_api/android.hardware.graphics.allocator/2; do
 dir=hal-src/$path
 cp -r "$dir/android" api/
 echo API "$path" "$(tail -1 "$dir/.hash")"
done
for path in common/aidl/aidl_api/android.hardware.common/2 graphics/common/aidl/aidl_api/android.hardware.graphics.common/5 graphics/composer/aidl/aidl_api/android.hardware.graphics.composer3/3 graphics/allocator/aidl/aidl_api/android.hardware.graphics.allocator/2; do
 dir=hal-src/$path
 "$aidl" --lang=ndk --structured --stability=vintf --version="${path##*/}" --hash="$(tail -1 "$dir/.hash")" --min_sdk_version=35 -Iapi --out=gen --header_out=hdr $(cd "$dir"; find android -name '*.aidl' | sed 's|^|api/|')
done
for pkg in android.hidl.base@1.0 android.hidl.manager@1.0 android.hardware.graphics.common@1.{0,1,2} android.hardware.graphics.mapper@{2.0,2.1,3.0,4.0} android.hardware.graphics.composer@2.{1,2,3,4}; do
 LD_LIBRARY_PATH=$PWD/hostlib ./hidl-gen -Lc++-headers -ohdr -randroid.hardware:hal-src -randroid.hidl:hidl/transport "$pkg"
done
cxx="$ndk/toolchains/llvm/prebuilt/linux-x86_64/bin/aarch64-linux-android35-clang++"
inc=(drm hdr core/{libutils/binder,libutils,libcutils,libsystem,libsync,libvendorsupport}/include core/libvendorsupport/include_llndk libbase/include logging/liblog/include hardware/include_all libdrm libdrm/include libdrm/include/drm native/libs/{binder/ndk/include_platform,nativebase/include,nativewindow/include,ui/include,gralloc/types/include,math/include,binder/include} hidl/{base,transport}/include fmq/base fmq/include hwb/include hal-src/common/support/include hal-src/graphics/mapper/stable-c/include)
find . -name gralloc_handle.h -o -name ComposerResources.h
inc+=(libdrm/android hal-src/graphics/composer/2.*/utils/*/include hal-src/graphics/composer/2.*/utils/include hardware/include_all/hardware)
flags=(-std=c++17 -fno-rtti -fPIC -nostdinc++ -isystem "$PWD/site" -isystem "$ndk/toolchains/llvm/prebuilt/linux-x86_64/sysroot/usr/include/c++/v1" -DHWC2_INCLUDE_STRINGIFICATION -DHWC2_USE_CPP11 -DUSE_IMAPPER4_METADATA_API)
for d in "${inc[@]}";do flags+=("-I$d");done
mkdir objs
sed -n '/name: "drm_hwcomposer_common"/,/name: "drm_hwcomposer_init_rc"/p' drm/Android.bp | grep -oE '[A-Za-z0-9_/]+\.cpp' >units
echo bufferinfo/legacy/BufferInfoLibdrm.cpp >>units
wc -l units
export CXX="$cxx"
printf '%s\n' "${flags[@]}" >flags
xargs -P4 -I{} bash -c '"$CXX" @flags -c drm/{} -o objs/$(basename {}).o 2>objs/$(basename {}).err' <units || {
 grep -h 'error:' objs/*.err | sort -u | head -30; exit 1;
}

"$cxx" @flags -c NativeHandle.cpp -o objs/native.o
sudo apt-get update -qq && sudo apt-get install -y erofs-utils
bash archives.sh
bash reference.sh
libs=()
for lib in android.hardware.graphics.composer@{2.1,2.2}-resources android.hardware.graphics.composer3-V3-ndk android.hardware.graphics.common-V5-ndk android.hardware.common-V2-ndk lib{log,ui,base,binder_ndk,cutils,drm,hardware,hidlbase,sync,utils,c++}; do
 for dir in ref/vendor/lib64 ref/system/system/lib64;do
  if [[ -f $dir/$lib.so ]];then libs+=("$dir/$lib.so");break;fi
 done
done
sha256sum "${libs[@]}" | tee composer-libs.txt
"$cxx" -nostdlib++ -Wl,--error-limit=0,-z,defs,--no-allow-shlib-undefined objs/*.o "${libs[@]}" -o composer3
sha256sum composer3
readelf -h -d composer3 | tee composer-elf.txt
readelf --dyn-syms -W composer3 > composer-symbols.txt

sha256sum drm/hwc3/hwc3-drm.{rc,xml} gbm/cros_gralloc/aidl/allocator.{rc,xml} gbm/cros_gralloc/mapper_stablec/mapper.minigbm.xml | tee composer-declarations.txt
cat drm/hwc3/hwc3-drm.{rc,xml} gbm/cros_gralloc/aidl/allocator.rc
grep -nE 'Mapper|Metadata|GetInstance|Legacy|GetBufferInfo|fourcc|modifier' drm/bufferinfo/{BufferInfoGetter,BufferInfoMapperMetadata}.cpp | tee composer-metadata.txt
