#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")"
export BT="$ANDROID_HOME/build-tools/36.0.0"
sdk="$ANDROID_HOME/platforms/android-35/android.jar"
tmp=$(mktemp -d)
mkdir -p kit screens fixtures
python3 stage.py "$tmp"
export TEST_PASS=$(openssl rand -hex 22)
echo "::add-mask::$TEST_PASS"
ks="$tmp/key.p12"
keytool -genkeypair -keystore "$ks" -storepass:env TEST_PASS -alias trial -keyalg RSA -keysize 3072 -validity 365 -dname CN=ModKitWavesTest
cert=$(keytool -exportcert -keystore "$ks" -storepass:env TEST_PASS -alias trial | sha256sum | cut -d' ' -f1)
echo "package dev.modkit.offline; class Pin { static final String CERT=\"$cert\"; }" > "$tmp/Certificate.java"
"$BT/aapt2" compile --dir res -o "$tmp/res.zip"
compile(){
    local target=$1
    shift
    local dir="$tmp/$target"
    mkdir -p "$dir/classes"
    javac -encoding UTF-8 -source 17 -target 17 -cp "$sdk" -d "$dir/classes" "$@"
    jar cf "$dir/code.jar" -C "$dir/classes" .
    "$BT/d8" --min-api 29 --lib "$sdk" --output "$dir" "$dir/code.jar"
}
package_apk(){
    local dir="$tmp/$1"
    cp "$2" "$dir/AndroidManifest.xml"
    "$BT/aapt2" link -I "$sdk" --manifest "$dir/AndroidManifest.xml" -o "$dir/base.apk" "$tmp/res.zip"
    zip -jq "$dir/base.apk" "$dir/classes.dex"
    "$BT/zipalign" -f 4 "$dir/base.apk" "$dir/aligned.apk"
    "$BT/apksigner" sign --v2-signing-enabled true --v3-signing-enabled true --ks "$ks" --ks-pass env:TEST_PASS --out "$dir/signed.apk" "$dir/aligned.apk"
    cp "$dir/signed.apk" "$3"
    "$BT/zipalign" -c 4 "$3"
}
compile game "$tmp"/{Certificate,Rules,Main,Variant,Arena,Track,Match,Schema}.java
package_apk game "$tmp/arena.xml" fixtures/previous.apk
package_apk game "$tmp/match.xml" kit/Waves-2.0.apk
python3 audit.py "$tmp" "$cert" catalog
compile manager "$tmp"/{Control,Transfer,Editor,Screen,Schema,Pin,Catalog}.java Archive.java
package_apk manager control.xml kit/ModKit-Waves-1.0.apk
python3 audit.py "$tmp" "$cert" verify
javac --release 17 -d "$tmp/unit" "$tmp"/{Schema,Pin,Catalog}.java Audit.java
java -cp "$tmp/unit" dev.modkit.waveskit.control.Audit
cp README-RU.txt NOTICE kit/
cat ../../LICENSE /usr/share/common-licenses/Apache-2.0 MIT.txt > kit/LICENSE
echo "${GITHUB_SHA:-local}" > kit/COMMIT
(cd kit && sha256sum *.apk COMMIT LICENSE NOTICE README-RU.txt > SHA256SUMS && sha256sum -c SHA256SUMS)
