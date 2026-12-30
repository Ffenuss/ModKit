set -euo pipefail
export GIT_CONFIG_COUNT=1 GIT_CONFIG_KEY_0=http.version GIT_CONFIG_VALUE_0=HTTP/1.1
tag=android-15.0.0_r1
base=https://android.googlesource.com/platform
fetch(){
 git clone -q --depth 1 --filter=blob:none --sparse -b "$tag" "$base/$1" "$2"
 echo "$1 $(git -C "$2" rev-parse HEAD)" | tee -a revisions
}
fetch hardware/interfaces hal
git -C hal sparse-checkout set audio/aidl common bluetooth/audio/aidl
fetch system/hardware/interfaces sys
git -C sys sparse-checkout set media
fetch system/media media
git -C media sparse-checkout set audio audio_utils alsa_utils
fetch frameworks/av av
git -C av sparse-checkout set media/audioaidlconversion media/libaudiofoundation
fetch external/tinyalsa tinyalsa
git -C tinyalsa sparse-checkout set include src
diff -u audio-v2/revisions revisions
find hal sys media av -name .hash | grep -E 'audio|hardware.common' | sort | sed -n '1,65p'
cd hal/audio/aidl
grep -E 'imports|common|android.hardware.audio|version:' Android.bp | sed -n '1,90p'
sed -n '1,152p' default/Android.bp
grep -A12 -E 'create(Input|Output)Stream' default/ModulePrimary.cpp
grep -nE 'Stub|Alsa|Mixer|Primary|connected' default/primary/StreamPrimary.cpp
find default -name '*.rc' -o -name '*.xml' | sed -n '1,28p'
cd ../../..
find tinyalsa -name '*.c'

ndk="$ANDROID_HOME/ndk/27.2.12479018"
aidl="$ANDROID_HOME/build-tools/35.0.0/aidl"
"$ANDROID_HOME/cmdline-tools/latest/bin/sdkmanager" "build-tools;35.0.0" "ndk;27.2.12479018" >/dev/null
echo "9f66f710d044e7b8539441d75a34a873445f6e803c6377f15dda1377495172e6  $aidl" | sha256sum -c -

mkdir api hdr gen
find hal/common -name .hash
for spec in android.hardware.common/2 android.hardware.common.fmq/1 android.media.audio.common.types/3 android.hardware.audio.common/3 android.hardware.audio.core.sounddose/2 android.hardware.audio.effect/2 android.hardware.audio.core/2 android.hardware.bluetooth.audio/4; do
 dir=$(find hal sys -type d -path "*/aidl_api/$spec" -print -quit)
 echo "$spec $dir"
 cp -r "$dir/android" api/
done
for spec in android.hardware.common/2 android.hardware.common.fmq/1 android.media.audio.common.types/3 android.hardware.audio.common/3 android.hardware.audio.core.sounddose/2 android.hardware.audio.effect/2 android.hardware.audio.core/2 android.hardware.bluetooth.audio/4; do
 dir=$(find hal sys -type d -path "*/aidl_api/$spec" -print -quit)
 echo "$spec $(tail -1 "$dir/.hash")"
 "$aidl" --lang=ndk --structured --stability=vintf --version="${spec##*/}" --hash="$(tail -1 "$dir/.hash")" --min_sdk_version=35 -Iapi --out=gen --header_out=hdr $(cd "$dir"; find android -name '*.aidl' | LC_ALL=C sort | sed 's|^|api/|')
done
bin="$ndk/toolchains/llvm/prebuilt/linux-x86_64/bin"
cxx="$bin/aarch64-linux-android35-clang++"
sha256sum gen/android/hardware/audio/{core/IModule,effect/IFactory}.cpp
cat hal/audio/aidl/default/android.hardware.audio.service-aidl.{xml,example.rc}
cat tinyalsa/Android.bp | sed -n '1,90p'
cd hal/audio/aidl/default
find . -iname '*Factory*.cpp' -o -name '*Mixer*'
cd ../../../..
clone() {
 local repo=$1 dst=$2
 shift 2
 git clone -q --depth 1 --filter=blob:none --sparse -b "$tag" "$base/$repo" "$dst"
 git -C "$dst" sparse-checkout set "$@"
 grep -Fx "$repo $(git -C "$dst" rev-parse HEAD)" composer.lock
}

clone system/core core libutils libcutils libsystem libvendorsupport
clone system/libbase libbase include
clone system/logging logging liblog
clone frameworks/native native libs
clone system/libfmq fmq include base
clone hardware/libhardware hardware include_all
for d in hal sys core native av media libbase; do
 git -C "$d" ls-tree -r --name-only HEAD | grep -E '/error/(Result|expected_utils).h|/audio_utils/|/audioaidlcommon/|/alsa_device_profile.h' | awk -v d="$d" -F '/include/' '{print d,$1}' | sort -u | sed -n '1,15p' || true
done
curl -fsSL --retry 2 "$base/manifest/+/refs/tags/$tag/default.xml?format=TEXT" | base64 -d | grep -E 'tinyalsa|liberror|libexpected|audio_utils' || true
git -C av sparse-checkout add media/liberror media/utils media/libmediautils media/libstagefright/foundation media/libaudioclient media/libaudiohal media/libmedia
fetch external/tinyalsa_new ta
git -C ta sparse-checkout set include src
fetch external/tinyxml2 xml
fetch external/fmtlib fmt
git -C fmt sparse-checkout set include
tail -3 revisions | diff -u audio-v2/native.lock -
# Preserve the nonzero-denominator assertion. Its upstream operand is misspelled.
bq=media/audio_utils/include/audio_utils/BiquadFilter.h
grep -F 'reduceCoefficients(const T& coef)' "$bq"
sed -n '428,448p' "$bq"
sed -i '437s/assert(coefs\[/assert(coef[/' "$bq"
grep -F 'assert(coef[offset + 3] != 0)' "$bq"
sha256sum "$bq"
"$bin/aarch64-linux-android35-clang" -fPIC -shared -Werror -Wno-macro-redefined -Ita/include ta/src/{mixer,mixer_hw,mixer_plugin,pcm,pcm_hw,pcm_plugin,snd_card_plugin}.c -Wl,-z,defs,-z,relro,-z,now,-z,max-page-size=16384,-soname,libtinyalsav2.so -ldl -o libtinyalsav2.so
sha256sum libtinyalsav2.so
"$bin/llvm-readelf" -hd libtinyalsav2.so | grep -E 'Machine:|NEEDED'
"$bin/llvm-nm" -D libtinyalsav2.so | grep -E ' T (pcm_open|pcm_write|mixer_open)'
find hal/audio/aidl/default/config -name Android.bp -exec grep -En 'xsd|package_name|api_dir|schema|name:' {} +
sha256sum hal/audio/aidl/default/{android.hardware.audio.service-aidl.*,config/audioPolicy/{,engine/}*.xsd}
cat ta/Android.bp | sed -n '1,78p'
find ta -name '*.c'
git -C hal ls-tree -r --name-only HEAD | grep -E 'audio.*(policy|engine).*xsd' || true
curl -fsSL "$base/prebuilts/build-tools/+/refs/tags/$tag/linux-x86/bin/?format=JSON" | grep -Ei 'xsdc|xsd_config' || true
d=hal/audio/aidl/default
bash schema15/build.sh
sha256sum schema15/build.sh
test "$(git -C libxml rev-parse HEAD)" = 37c2e690d875f6a2ae2a943a0ebcacab863bb0e2
sha256sum -c audio-v2/schemas.sha256
git -C av ls-tree -r --name-only HEAD | grep '/MediaDefs.h' || true
git -C av sparse-checkout add media/libmediahelper media/libstagefright media/module libaudiohal
fetch system/apex apex
test "$(git -C apex rev-parse HEAD)" = 896cdde58b67ddbf37ffdfe06f5b2567ef770f70
git -C apex ls-tree -r --name-only HEAD | grep -E 'apexsupport|apex_info.*h' || true
git -C apex sparse-checkout set libs
grep -nE 'include|AApex' "$d"/EffectConfig.cpp | head -35 || true
sed -n '78,107p' "$d"/include/core-impl/XmlConverter.h
find "$ndk" -name '*apex*.h' | head -12 || true
inc=(hdr apex/libs/*/include av/media/module/*/include av/media/libstagefright/*/include schemas/include xsdc/utils/include libxml/include "$d" "$d/include" "$d/primary" hal/audio/aidl/common/include hal/audio/aidl/common media/{audio,audio_utils,alsa_utils}/include ta/include xml fmt/include expected/include fmq/base core/{libutils,libutils/binder,libcutils,libsystem}/include core/libvendorsupport/include_llndk logging/liblog/include libbase/include native/libs/binder/ndk/include_platform native/libs/binder/include fmq/include hardware/include_all av/media/*/include media/*/include hal/audio/aidl/*/include av/media/libstagefright/foundation/include)
fetch() {
 curl -fsSL --retry 3 "https://android.googlesource.com/platform/$1/+/refs/tags/android-15.0.0_r1/$2?format=TEXT" | base64 -d > "$3"
 echo "$4  $3" | sha256sum -c -
}
mkdir site
fetch hardware/interfaces common/support/NativeHandle.cpp NativeHandle.cpp a571bf181d65f710d449a6605a129215f3575add52b47ddbd555cd3fcff2e763
fetch prebuilts/clang/host/linux-x86 clang-r522817/include/c++/v1/__config_site site/__config_site 0abe5dbd76f116330d3ac6569d40bbb9bcabd41b2cfb2bc374a89bf16bd66859
fetch prebuilts/clang/host/linux-x86 clang-r522817/include/x86_64-unknown-linux-gnu/c++/v1/__config_site site/__config_site f5ffe3b09de60442dd928301ad6c104111f72f7532ddc166d33dd4db0ded2dc3
sudo apt-get update -qq
sudo apt-get install -y erofs-utils gdisk fdisk
bash archives.sh
bash reference.sh
libs=()
for lib in lib{binder_ndk,log,c++,base,cutils,utils,fmq,hidlbase,xml2,audioutils,media_helper,stagefright_foundation,mediautils_vendor,hardware,sync,alsautilsv2,processgroup}; do
 for dir in ref/vendor/lib64 ref/system/system/lib64;do
  if [[ -f $dir/$lib.so ]];then libs+=("$dir/$lib.so");break;fi
 done
done
sha256sum "${libs[@]}"
find media/alsa_utils hal/audio/aidl/common av/media/audioaidlconversion -name '*.cpp' | sed -n '1,48p'
find ref/vendor/lib64 -iname '*audio*' | sort

python3 audio-v2/product.py
printf '%s\n' -nostdinc++ -isystem "$PWD/site" -isystem "$ndk/toolchains/llvm/prebuilt/linux-x86_64/sysroot/usr/include/c++/v1" -fdata-sections -ffunction-sections >abi.rsp
find ref/system -name libc.so -o -name '*.runtime*.apex'
for a in ref/{vendor,system/system}/lib64/*.so; do
 if readelf --dyn-syms -W "$a" 2>/dev/null | grep 'UND.*android_mallopt' >/dev/null;then echo MALL "$a";fi
done
flags=(@abi.rsp -fno-rtti -DBACKEND_NDK -D__ANDROID_VENDOR_API__=202404 -std=c++20 -fPIC -D__ANDROID_VENDOR__ -D__ANDROID_VNDK__)
head -58 av/media/audioaidlconversion/include/media/AidlConversionUtil.h
head -48 av/media/audioaidlconversion/include/media/AidlConversionCppNdk-impl.h
for dir in "${inc[@]}"; do flags+=("-I$dir");done
find media -name Android.bp | head -20 || true
for f in media/alsa_utils/{alsa_device_profile,alsa_device_proxy,alsa_format,alsa_logging}.c; do
 "$bin/aarch64-linux-android35-clang" -fPIC -D__ANDROID_VENDOR__ -Ita/include -Imedia/alsa_utils/include -Ilogging/liblog/include -Icore/libcutils/include -Icore/libutils/include -Imedia/audio/include -Imedia/audio_utils/include -Icore/libsystem/include -Icore/libutils/binder/include -c "$f" -o "$(basename "$f").o" || failed=1
done
printf '%s\n' "${flags[@]}" > impl.rsp
export cxx
git -C av ls-tree -r --name-only HEAD | grep -Ei 'downmix|aidl.*effect.*(bp|cpp)' | sed -n '1,35p'
ls ref/vendor/lib64/soundfx
sed -n '110,147p' av/media/audioaidlconversion/Android.bp
printf '%s\n' hal/audio/aidl/common/{StreamWorker,EffectRangeSpecific}.cpp av/media/audioaidlconversion/{AidlConversionCppNdk,AidlConversionNdk}.cpp av/media/libmediahelper/TypeConverter.cpp xml/tinyxml2.cpp schemas/*.cpp "$d"/{primary/*,alsa/*,ModulePrimary,main,EffectMain,EffectFactory,EffectConfig,Config,Configuration,AudioPolicyConfigXmlConverter,EngineConfigXmlConverter,AidlConversionXsdc,XsdcConversion,Module,Stream,SoundDose,Telephony}.cpp | xargs -P4 -n1 bash -ec 'f=$1; echo "IMPLEMENTATION $f"; "$cxx" @impl.rsp -ferror-limit=3 -c "$f" -o "$(basename "$f").o"' _ || failed=1
for o in *.cpp.o; do sha256sum "$o"; "$bin/llvm-readelf" -h "$o" | grep Machine; done
mkdir obj
export cxx
find gen -name '*.cpp' -print0 | xargs -0 -n1 -P4 bash -ec 'f=$1; "$cxx" @abi.rsp -std=c++20 -fPIC -Ihdr -c "$f" -o "obj/${f//\//_}.o"' _
"$cxx" -shared -Wl,-z,defs,-z,now,-z,relro,-z,max-page-size=16384 -Wl,-soname,libmodkit_audio_ipc_probe.so obj/*.o -nostdlib++ -Wl,--as-needed "${libs[@]}" -o libmodkit_audio_ipc_probe.so
sha256sum libmodkit_audio_ipc_probe.so
"$bin/llvm-readelf" -hd libmodkit_audio_ipc_probe.so | grep -E 'Machine:|NEEDED'
"$bin/llvm-nm" -DC libmodkit_audio_ipc_probe.so | grep -E 'Bn(Module|Factory)::Bn| U AIBinder_' | head -25 || true

if [[ -z ${failed:-} ]]; then
 mv EffectMain.cpp.o effect-entry.o
 if ! "$cxx" -pie -Wl,-z,defs,-z,relro,-z,now,-z,max-page-size=16384,--error-limit=0 *.cpp.o *.c.o obj/*.o -L. -ltinyalsav2 -nostdlib++ -Wl,--gc-sections,--as-needed "${libs[@]}" ref/system/system/lib64/bootstrap/libc.so ref/system/system/lib64/bootstrap/libdl.so -ldl -o audio-service 2>link.log; then
    grep 'undefined symbol:' link.log | cut -c1-155 | sort -u > unresolved.txt || true
    wc -l unresolved.txt
    sed -n '1,160p' unresolved.txt
    grep 'error:' link.log | grep -v 'undefined symbol:' | head -10 || true
    sha256sum link.log
    failed=1
 else
    sha256sum audio-service
    "$bin/llvm-nm" -uD audio-service | head -25 || true
    "$bin/llvm-readelf" -hd audio-service | grep -E 'Machine:|NEEDED'
    mkdir audio-out
    cp audio-service libtinyalsav2.so audio-out/
 fi
fi
if test -f effect-entry.o; then
 "$cxx" -pie -Wl,-z,defs,-z,relro,-z,now,-z,max-page-size=16384,--error-limit=0 effect-entry.o EffectFactory.cpp.o EffectConfig.cpp.o tinyxml2.cpp.o EffectRangeSpecific.cpp.o obj/*.o -nostdlib++ -Wl,--gc-sections,--as-needed "${libs[@]}" ref/system/system/lib64/bootstrap/{libc,libdl}.so -ldl -o effect-service
 sha256sum effect-service
 readelf -hd effect-service | grep -E 'Machine:|NEEDED'
 cp effect-service audio-out/
fi
test "${failed:-0}" = 0
git -C av sparse-checkout add media/libeffects/downmix media/libeffects/include
cat av/media/libeffects/downmix/Android.bp
grep -i downmix "$d/audio_effects_config.xml"
grep -nE 'ConfigName|\.xml|[Ll]ib[Pp]ath' "$d"/{EffectMain,EffectConfig}.cpp
mkdir fx
for tree in av media hardware; do
 path=$(git -C "$tree" ls-tree -r --name-only HEAD | grep '/audio_effects/effect_downmix.h
for src in "$d"/{EffectImpl,EffectContext,EffectThread}.cpp av/media/libeffects/downmix/aidl/*.cpp; do
 "$cxx" @impl.rsp -Iav/media/libeffects/downmix/aidl -Imedia/audio/include/system -Iav/media/libeffects/include -c "$src" -o "fx/$(basename "$src").o"
done
"$cxx" -shared -Wl,-z,defs,-z,relro,-z,now,-z,max-page-size=16384,--error-limit=0,-soname,libdownmixaidl.so fx/*.o EffectRangeSpecific.cpp.o StreamWorker.cpp.o AidlConversion*.o obj/*.o -nostdlib++ -Wl,--gc-sections,--as-needed "${libs[@]}" ref/system/system/lib64/bootstrap/{libc,libdl}.so -ldl -o audio-out/libdownmixaidl.so
readelf -hd audio-out/libdownmixaidl.so | grep -E 'Machine:|NEEDED'
"$bin/llvm-nm" -D audio-out/libdownmixaidl.so | grep -Ei ' T (createEffect|queryEffect|destroyEffect)'
cp "$d"/{android.hardware.audio.service-aidl.xml,android.hardware.audio.service-aidl.example.rc,audio_effects_config.xml} audio-out/
sha256sum audio-out/*

 | head -1 || true)
 if [[ -n $path ]]; then
    git -C "$tree" sparse-checkout add "$(dirname "$path")"
    echo "-I$tree/${path%/audio_effects/*}" >>impl.rsp
    echo "$tree/$path"
 fi
done
for src in "$d"/{EffectImpl,EffectContext,EffectThread}.cpp av/media/libeffects/downmix/aidl/*.cpp; do
 "$cxx" @impl.rsp -Iav/media/libeffects/downmix/aidl -c "$src" -o "fx/$(basename "$src").o"
done
"$cxx" -shared -Wl,-z,defs,-z,relro,-z,now,-z,max-page-size=16384,--error-limit=0,-soname,libdownmixaidl.so fx/*.o EffectRangeSpecific.cpp.o StreamWorker.cpp.o AidlConversion*.o obj/*.o -nostdlib++ -Wl,--gc-sections,--as-needed "${libs[@]}" ref/system/system/lib64/bootstrap/{libc,libdl}.so -ldl -o audio-out/libdownmixaidl.so
readelf -hd audio-out/libdownmixaidl.so | grep -E 'Machine:|NEEDED'
"$bin/llvm-nm" -D audio-out/libdownmixaidl.so | grep -Ei ' T (createEffect|queryEffect|destroyEffect)'
cp "$d"/{android.hardware.audio.service-aidl.xml,android.hardware.audio.service-aidl.example.rc,audio_effects_config.xml} audio-out/
sha256sum audio-out/*

