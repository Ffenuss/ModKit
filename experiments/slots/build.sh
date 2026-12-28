#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")"
bt="$ANDROID_HOME/build-tools/36.0.0"
android="$ANDROID_HOME/platforms/android-35/android.jar"
out=$(mktemp -d)
trap 'rm -rf "$out"' EXIT
export SLOTS_PASS=$(openssl rand -hex 24)
keytool -genkeypair -keystore "$out/test.jks" -alias local -storepass:env SLOTS_PASS -keypass:env SLOTS_PASS \
  -keyalg RSA -validity 365 -dname CN=ModKitLocalTrial

build() {
    local name=$1
    shift
    local dir="$out/$name"
    mkdir -p "$dir/classes"
    if [[ "$name" == game* || "$name" == reader* ]]; then
        local base=${name%[0-9]}
        local version=${name#"$base"}
        version=${version:-1}
        sed "s/versionCode=\"1\"/versionCode=\"$version\"/;s/versionName=\"1.0\"/versionName=\"$version.0\"/" "$base.xml" > "$dir/AndroidManifest.xml"
    else
        cp "$name.xml" "$dir/AndroidManifest.xml"
    fi
    "$bt/aapt2" link -I "$android" --manifest "$dir/AndroidManifest.xml" -o "$dir/raw.apk"
    javac --release 8 -classpath "$android" -d "$dir/classes" Screen.java Schema.java "$@"
    jar cf "$dir/code.jar" -C "$dir/classes" .
    "$bt/d8" --min-api 29 --lib "$android" --output "$dir" "$dir/code.jar"
    (cd "$dir" && zip -q raw.apk classes.dex)
    "$bt/zipalign" -f 4 "$dir/raw.apk" "$dir/aligned.apk"
    "$bt/apksigner" sign --ks "$out/test.jks" --ks-pass env:SLOTS_PASS --out "$name.apk" "$dir/aligned.apk"
    "$bt/apksigner" verify --print-certs "$name.apk"
}
build game Original.java Variant.java
if [[ "${SLOT_CHECKS:-0}" == 1 ]]; then
    keytool -genkeypair -keystore "$out/other.jks" -alias other -storepass:env SLOTS_PASS -keypass:env SLOTS_PASS \
      -keyalg RSA -validity 2 -dname CN=DifferentFixture
    cp "$out/game/aligned.apk" unsigned.apk
    "$bt/apksigner" sign --ks "$out/other.jks" --ks-pass env:SLOTS_PASS --out other-signer.apk "$out/game/aligned.apk"
    "$bt/apksigner" verify --print-certs other-signer.apk
fi
build game2 Original.java Variant.java
build game3 Original.java Variant.java
sed 's/package dev.modkit.slots.game;/package dev.modkit.slots.reader;/;s/extends Original/extends Reader/' Variant.java > "$out/Variant.java"
build reader Reader.java "$out/Variant.java"
build reader2 Reader.java "$out/Variant.java"
python3 catalog.py "$out/Catalog.java"
build control Control.java Transfer.java Editor.java ImportApk.java Archive.java Pin.java "$out/Catalog.java"
if [[ "${SLOT_CHECKS:-0}" == 1 ]]; then
    build checks Checks.java Transfer.java ImportApk.java Archive.java Pin.java "$out/Catalog.java"
fi
sha256sum game.apk game2.apk game3.apk control.apk
