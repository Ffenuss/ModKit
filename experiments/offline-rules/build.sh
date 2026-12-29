#!/bin/bash
set -euo pipefail
bt="$ANDROID_HOME/build-tools/35.0.0"
jar="$ANDROID_HOME/platforms/android-35/android.jar"
out=$(mktemp -d)
ks="$out/test.p12"
keytool -genkeypair -keystore "$ks" -storepass android -alias test -keyalg RSA -validity 1 -dname CN=CI
pin=$(keytool -exportcert -keystore "$ks" -storepass android -alias test | sha256sum | cut -d' ' -f1)
echo "package dev.modkit.offline; class Pin { static final String CERT=\"$pin\"; }" > "$out/Pin.java"
javac -encoding UTF-8 -source 17 -target 17 -classpath "$jar" -d "$out" Rules.java Main.java Arena.java Track.java Match.java "$out/Pin.java"
"$bt/aapt2" link -I "$jar" --manifest AndroidManifest.xml -o "$out/base.apk"
"$bt/d8" --min-api 29 --lib "$jar" --output "$out" "$out"/dev/modkit/offline/*.class
zip -jq "$out/base.apk" "$out/classes.dex"
"$bt/zipalign" 4 "$out/base.apk" "$out/aligned.apk"
"$bt/apksigner" sign --ks "$ks" --ks-pass pass:android --out probe.apk "$out/aligned.apk"
"$bt/apksigner" verify --verbose --print-certs probe.apk
sha256sum probe.apk
