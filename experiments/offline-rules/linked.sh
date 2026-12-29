#!/bin/bash
set -euo pipefail
# Called from isolation/demo during the linked build, using its ephemeral signing identity.
dir=../../offline-rules
bt="$ANDROID_HOME/build-tools/36.0.0"
jar="$ANDROID_HOME/platforms/android-35/android.jar"
out=$(mktemp -d)
ks="$GODOT_ANDROID_KEYSTORE_DEBUG_PATH"
pin=$(keytool -exportcert -keystore "$ks" -storepass:env GODOT_ANDROID_KEYSTORE_DEBUG_PASSWORD -alias androiddebugkey | sha256sum | cut -d' ' -f1)
echo "package dev.modkit.offline; class Pin { static final String CERT=\"$pin\"; }" > "$out/Pin.java"
javac -encoding UTF-8 -source 17 -target 17 -classpath "$jar" -d "$out" "$dir"/{Rules,Main,Variant,Arena,Track,Match}.java Schema.java "$out/Pin.java"
manifest=linked
if [[ "$WAVES" != 1 ]]; then manifest=arena; fi
jar cf "$out/code.jar" -C "$out" dev
"$bt/d8" --min-api 29 --lib "$jar" --output "$out" "$out/code.jar"
for name in waves match; do
    if [[ "$name" == match ]]; then
        [[ "$WAVES" == 3 ]] || break
        manifest=match
    fi
    cp "$dir/$manifest.xml" "$out/AndroidManifest.xml"
    "$bt/aapt2" link -I "$jar" --manifest "$out/AndroidManifest.xml" -o "$out/base.apk"
    zip -jq "$out/base.apk" "$out/classes.dex"
"$bt/zipalign" -f 4 "$out/base.apk" "$out/aligned.apk"
"$bt/apksigner" sign --ks "$ks" --ks-pass env:GODOT_ANDROID_KEYSTORE_DEBUG_PASSWORD --out "../build/$name.apk" "$out/aligned.apk"
"$bt/apksigner" verify --verbose --print-certs "../build/$name.apk"
done
