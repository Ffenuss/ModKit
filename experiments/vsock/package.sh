#!/usr/bin/env bash
set -euo pipefail
ndk="$ANDROID_HOME/ndk/27.2.12479018/toolchains/llvm/prebuilt/linux-x86_64/bin"
bt="$ANDROID_HOME/build-tools/35.0.0"
jar="$ANDROID_HOME/platforms/android-35/android.jar"
mkdir -p classes lib/x86_64
out=lib/x86_64
"$ndk/llvm-strip" -o "$out/libvm.so" ../qemu/build-x86_64/qbuild/qemu-system-aarch64
"$ndk/llvm-strip" -o "$out/libvsock.so" device/target/x86_64-linux-android/release/vhost-device-vsock
cp ../gfx/build/libgfxstream_backend.so "$out/"
"$ndk/x86_64-linux-android30-clang" -Wall -Werror -O2 -fPIE -pie -Wl,-z,max-page-size=16384 bridge.c -I../gfx/gfxstream/host/include -L"$out" -lgfxstream_backend -Wl,-rpath,'$ORIGIN' -o "$out/libbridge.so"
sha256sum "$out"/*
javac -source 8 -target 8 -classpath "$jar" -d classes Probe.java
"$bt/d8" --min-api 29 --lib "$jar" classes/org/modkit/vsock/*.class
"$bt/aapt2" link -I "$jar" --manifest AndroidManifest.xml -A assets -o unsigned.apk
zip -q unsigned.apk classes.dex lib/x86_64/*.so
"$bt/zipalign" -f 4 unsigned.apk aligned.apk
keytool -genkeypair -keystore "$RUNNER_TEMP/probe.p12" -storepass android -alias test -keyalg RSA -validity 1 -dname CN=CI
"$bt/apksigner" sign --ks "$RUNNER_TEMP/probe.p12" --ks-pass pass:android --out probe.apk aligned.apk
"$bt/apksigner" verify probe.apk
wc -c probe.apk
sha256sum probe.apk
