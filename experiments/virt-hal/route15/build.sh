set -euo pipefail
base=https://android.googlesource.com/platform
for path in hardware/interfaces/+/488942f82bd1bc9ad1cb65a02c71421dc3a6a3d6/audio/aidl/default/{Module,ModulePrimary,EffectConfig,main,primary/StreamPrimary,StreamSwitcher}.cpp frameworks/av/+/1863cb0ea5a9e1340f11a435618ff863e017da29/media/audioaidlconversion/Android.bp; do
 echo "SOURCE $path"
 curl -fsSL --retry 3 "$base/$path?format=TEXT" | base64 -d > src
 case "$path" in
 *StreamPrimary.cpp) sed -n '111,149p;187,223p' src;;
 *StreamSwitcher.cpp) grep -nE 'Stub|InnerStream|init\(' src;;
 *Module.cpp) sed -n '109,126p' src;;
 *ModulePrimary.cpp) sed -n '44,61p' src;;
 *EffectConfig.cpp) sed -n '85,120p' src;;
 *main.cpp) sed -n '72,120p' src;;
 *) head -5 src;;
 esac
done
