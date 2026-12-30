set -euo pipefail
export GIT_CONFIG_COUNT=1 GIT_CONFIG_KEY_0=http.version GIT_CONFIG_VALUE_0=HTTP/1.1
tag=android-15.0.0_r1
base=https://android.googlesource.com/platform
fetch(){
 git clone -q --depth 1 --filter=blob:none --sparse -b "$tag" "$base/$1" "$2"
 echo "$1 $(git -C "$2" rev-parse HEAD)" | tee -a revisions
}
fetch hardware/interfaces hal
git -C hal sparse-checkout set audio/aidl common/aidl bluetooth/audio/aidl
fetch system/hardware/interfaces sys
git -C sys sparse-checkout set media
fetch system/media media
git -C media sparse-checkout set audio audio_utils alsa_utils
fetch frameworks/av av
git -C av sparse-checkout set media/audioaidlconversion media/libaudiofoundation
fetch external/tinyalsa tinyalsa
git -C tinyalsa sparse-checkout set include src
cat revisions
find hal sys media av -name .hash | grep -E 'audio|hardware.common' | sort | head -65
cd hal/audio/aidl
grep -E 'imports|common|android.hardware.audio|version:' Android.bp | head -90
sed -n '1,152p' default/Android.bp
grep -A12 -E 'create(Input|Output)Stream' default/ModulePrimary.cpp
grep -nE 'Stub|Alsa|Mixer|Primary|connected' default/primary/StreamPrimary.cpp
find default -name '*.rc' -o -name '*.xml' | head -28
cd ../../..
find tinyalsa -name '*.c'
