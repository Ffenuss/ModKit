set -euo pipefail
base=https://android.googlesource.com/platform
for path in hardware/interfaces/+/488942f82bd1bc9ad1cb65a02c71421dc3a6a3d6/audio/aidl/default/{Module,ModulePrimary,EffectConfig,main,primary/StreamPrimary}.cpp frameworks/av/+/1863cb0ea5a9e1340f11a435618ff863e017da29/media/audioaidlconversion/Android.bp; do
 echo "SOURCE $path"
 curl -fsSL --retry 3 "$base/$path?format=TEXT" | base64 -d > src
 grep -nE 'Stub|stub|new |make<|createInstance|Module::Type|Module::create|Bluetooth|mixer|Mixer|AApex|__ANDROID_APEX__|createStream|VENDOR|\.cpp"' src | sed -n '1,75p'
done
