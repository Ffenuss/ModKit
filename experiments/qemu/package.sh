#!/usr/bin/env bash
set -euo pipefail
ndk="$ANDROID_HOME/ndk/27.2.12479018/toolchains/llvm/prebuilt/linux-x86_64/bin"
bt="$ANDROID_HOME/build-tools/35.0.0"
jar="$ANDROID_HOME/platforms/android-35/android.jar"
mkdir -p assets classes lib/x86_64
"$ndk/aarch64-linux-android29-clang" -c guest.S -o guest.o
"$ndk/llvm-objcopy" -O binary -j .text guest.o assets/guest.bin
"$ndk/llvm-strip" -o lib/x86_64/libqemu.so build-x86_64/qbuild/qemu-system-aarch64
sha256sum assets/guest.bin lib/x86_64/libqemu.so
javac -source 8 -target 8 -classpath "$jar" -d classes Probe.java
"$bt/d8" --min-api 29 --lib "$jar" classes/org/modkit/qemuprobe/*.class
"$bt/aapt2" link --debug-mode -I "$jar" --manifest AndroidManifest.xml -A assets -o unsigned.apk
zip -q unsigned.apk classes.dex lib/x86_64/libqemu.so
"$bt/zipalign" -f 4 unsigned.apk aligned.apk
keytool -genkeypair -keystore "$RUNNER_TEMP/probe.p12" -storepass android -alias test -keyalg RSA -validity 1 -dname CN=CI
"$bt/apksigner" sign --ks "$RUNNER_TEMP/probe.p12" --ks-pass pass:android --out probe.apk aligned.apk
"$bt/apksigner" verify probe.apk
wc -c probe.apk
sha256sum probe.apk
