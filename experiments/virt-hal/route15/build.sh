set -euo pipefail
base=https://android.googlesource.com/platform/hardware/interfaces/+/488942f82bd1bc9ad1cb65a02c71421dc3a6a3d6/audio/aidl/default
for path in main.cpp EffectMain.cpp EffectConfig.cpp EffectFactory.cpp audio_effects_config.xml Android.bp primary/PrimaryMixer.cpp; do
 echo "SOURCE $path"
 curl -fsSL --retry 3 "$base/$path?format=TEXT" | base64 -d > src
 case "$path" in
 main.cpp|EffectMain.cpp) sed -n '30,156p' src;;
 Android.bp) sed -n '154,310p' src;;
 *) grep -Ein 'config|library |libpath|mixer_open|apex|stub|effect.*path|effect.*xml' src | sed -n '1,20p' || true;;
 esac
done
