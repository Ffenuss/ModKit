#!/usr/bin/env bash
set -euo pipefail
ndk="$ANDROID_HOME/ndk/27.2.12479018/toolchains/llvm/prebuilt/linux-x86_64/bin"
bt="$ANDROID_HOME/build-tools/35.0.0"
jar="$ANDROID_HOME/platforms/android-35/android.jar"
mkdir -p classes lib/{arm64-v8a,x86_64}
extra=()
if [[ -f build/libgfxstream_backend.so ]]; then
    cp build/libgfxstream_backend.so lib/x86_64/
    extra+=(-DTEST_BACKEND=1 -Igfxstream/host/include -Lbuild -lgfxstream_backend)
fi
for abi in arm64-v8a x86_64; do
    cpu=x86_64
    if [[ $abi == arm64-v8a ]]; then cpu=aarch64; fi
    if [[ "$abi" == arm64-v8a && -f build/libgfxstream_backend.so ]]; then continue; fi
    "$ndk/$cpu-linux-android29-clang" -Wall -Werror -O2 -fPIE -pie -Wl,-z,max-page-size=16384 render.c "${extra[@]}" -ldl -Wl,-rpath,\$ORIGIN -lEGL -lGLESv2 -lvulkan -o "lib/$abi/librender.so"
    "$ndk/llvm-readelf" -d "lib/$abi/librender.so" | grep NEEDED
done
sha256sum lib/*/*
javac -source 8 -target 8 -classpath "$jar" -d classes Probe.java
"$bt/d8" --min-api 29 --lib "$jar" classes/org/modkit/graphics/*.class
"$bt/aapt2" link -I "$jar" --manifest AndroidManifest.xml -o unsigned.apk
zip -q unsigned.apk classes.dex lib/*/*.so
"$bt/zipalign" -f 4 unsigned.apk aligned.apk
keytool -genkeypair -keystore "$RUNNER_TEMP/probe.p12" -storepass android -alias test -keyalg RSA -validity 1 -dname CN=CI
"$bt/apksigner" sign --ks "$RUNNER_TEMP/probe.p12" --ks-pass pass:android --out probe.apk aligned.apk
"$bt/apksigner" verify probe.apk
wc -c probe.apk
sha256sum probe.apk
