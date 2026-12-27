#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")"
bt="$ANDROID_HOME/build-tools/36.0.0"
android="$ANDROID_HOME/platforms/android-35/android.jar"
out=$(mktemp -d)
trap 'rm -rf "$out"' EXIT
keytool -genkeypair -keystore "$out/test.jks" -alias local -storepass android -keypass android \
  -keyalg RSA -validity 2 -dname CN=SlotsCI

build() {
    local name=$1
    shift
    local dir="$out/$name"
    mkdir -p "$dir/classes"
    cp "$name.xml" "$dir/AndroidManifest.xml"
    "$bt/aapt2" link -I "$android" --manifest "$dir/AndroidManifest.xml" -o "$dir/raw.apk"
    javac --release 8 -classpath "$android" -d "$dir/classes" Screen.java "$@"
    jar cf "$dir/code.jar" -C "$dir/classes" .
    "$bt/d8" --min-api 29 --lib "$android" --output "$dir" "$dir/code.jar"
    (cd "$dir" && zip -q raw.apk classes.dex)
    "$bt/zipalign" -f 4 "$dir/raw.apk" "$dir/aligned.apk"
    "$bt/apksigner" sign --ks "$out/test.jks" --ks-pass pass:android --out "$name.apk" "$dir/aligned.apk"
    "$bt/apksigner" verify --print-certs "$name.apk"
}
build game Original.java Variant.java
pin=$(sha256sum game.apk | cut -d' ' -f1)
echo "package dev.modkit.slots.control; final class Pin { static final String HASH = \"$pin\"; }" > "$out/Pin.java"
build control Control.java "$out/Pin.java"
sha256sum game.apk control.apk
