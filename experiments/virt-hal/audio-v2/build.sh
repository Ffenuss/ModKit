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
for spec in android.hardware.common/2 android.hardware.common.fmq/1 android.media.audio.common.types/3 android.hardware.audio.common/3 android.hardware.audio.core.sounddose/2 android.hardware.audio.effect/2 android.hardware.audio.core/2; do
 dir=$(find hal sys -type d -path "*/aidl_api/$spec" -print -quit)
 echo "$spec $dir"
 cp -r "$dir/android" api/
done
for spec in android.hardware.common/2 android.hardware.common.fmq/1 android.media.audio.common.types/3 android.hardware.audio.common/3 android.hardware.audio.core.sounddose/2 android.hardware.audio.effect/2 android.hardware.audio.core/2; do
 dir=$(find hal sys -type d -path "*/aidl_api/$spec" -print -quit)
 echo "$spec $(tail -1 "$dir/.hash")"
 "$aidl" --lang=ndk --structured --stability=vintf --version="${spec##*/}" --hash="$(tail -1 "$dir/.hash")" --min_sdk_version=35 -Iapi --out=gen --header_out=hdr $(cd "$dir"; find android -name '*.aidl' | sed 's|^|api/|')
done
bin="$ndk/toolchains/llvm/prebuilt/linux-x86_64/bin"
cxx="$bin/aarch64-linux-android35-clang++"
sha256sum gen/android/hardware/audio/{core/IModule,effect/IFactory}.cpp
"$cxx" -std=c++20 -fPIC -Ihdr -c gen/android/hardware/audio/core/IModule.cpp
