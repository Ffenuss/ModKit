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
    if [[ "$name" == game* ]]; then
        local version=${name#game}
        version=${version:-1}
        sed "s/versionCode=\"1\"/versionCode=\"$version\"/;s/versionName=\"1.0\"/versionName=\"$version.0\"/" game.xml > "$dir/AndroidManifest.xml"
    else
        cp "$name.xml" "$dir/AndroidManifest.xml"
    fi
    if [[ "$name" == control && "${SLOT_CHECKS:-0}" == 1 ]]; then
        sed -i '/<application/i\  <instrumentation android:name=".Checks" android:targetPackage="dev.modkit.slots.control"/>' "$dir/AndroidManifest.xml"
        set -- "$@" Checks.java
    fi
    "$bt/aapt2" link -I "$android" --manifest "$dir/AndroidManifest.xml" -o "$dir/raw.apk"
    javac --release 8 -classpath "$android" -d "$dir/classes" Screen.java Schema.java "$@"
    jar cf "$dir/code.jar" -C "$dir/classes" .
    "$bt/d8" --min-api 29 --lib "$android" --output "$dir" "$dir/code.jar"
    (cd "$dir" && zip -q raw.apk classes.dex)
    "$bt/zipalign" -f 4 "$dir/raw.apk" "$dir/aligned.apk"
    "$bt/apksigner" sign --ks "$out/test.jks" --ks-pass pass:android --out "$name.apk" "$dir/aligned.apk"
    "$bt/apksigner" verify --print-certs "$name.apk"
}
build game Original.java Variant.java
if [[ "${SLOT_CHECKS:-0}" == 1 ]]; then
    keytool -genkeypair -keystore "$out/other.jks" -alias other -storepass android -keypass android \
      -keyalg RSA -validity 2 -dname CN=DifferentFixture
    "$bt/apksigner" sign --ks "$out/other.jks" --ks-pass pass:android --out other-signer.apk "$out/game/aligned.apk"
    "$bt/apksigner" verify --print-certs other-signer.apk
fi
build game2 Original.java Variant.java
build game3 Original.java Variant.java
pin2=$(sha256sum game2.apk | cut -d' ' -f1)
pin=$(sha256sum game.apk | cut -d' ' -f1)
echo "package dev.modkit.slots.control; final class Pin { static final String HASH = \"$pin\"; static final String NEXT = \"$pin2\"; }" > "$out/Pin.java"
build control Control.java Editor.java ImportApk.java Archive.java "$out/Pin.java"
sha256sum game.apk game2.apk game3.apk control.apk
