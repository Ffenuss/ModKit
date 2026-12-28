#!/usr/bin/env bash
set -euo pipefail
ndk="$ANDROID_HOME/ndk/27.2.12479018/toolchains/llvm/prebuilt/linux-x86_64/bin"
bt="$ANDROID_HOME/build-tools/35.0.0"
jar="$ANDROID_HOME/platforms/android-35/android.jar"
ndk="$ANDROID_HOME/ndk/27.2.12479018/toolchains/llvm/prebuilt/linux-x86_64/bin"
"$ndk/x86_64-linux-android35-clang" -Wall -Werror -fPIE -pie control.c -o lib/x86_64/libndkcontrol.so
readelf -lW lib/x86_64/libndkcontrol.so | grep interpreter
mkdir classes assets
cp ../rutabaga/AndroidManifest.xml .
javac -source 8 -target 8 -classpath "$jar" -d classes Probe.java
"$bt/d8" --min-api 29 --lib "$jar" classes/org/modkit/rutatest/*.class
"$bt/aapt2" link -I "$jar" --manifest AndroidManifest.xml -A assets -o unsigned.apk
zip -q unsigned.apk classes.dex lib/x86_64/*
"$bt/zipalign" -f 4 unsigned.apk aligned.apk
keytool -genkeypair -keystore "$RUNNER_TEMP/probe.p12" -storepass android -alias test -keyalg RSA -validity 1 -dname CN=CI
"$bt/apksigner" sign --ks "$RUNNER_TEMP/probe.p12" --ks-pass pass:android --out probe.apk aligned.apk
"$bt/apksigner" verify probe.apk
wc -c probe.apk
sha256sum probe.apk
