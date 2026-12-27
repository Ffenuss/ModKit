#!/usr/bin/env bash
# Standalone SDK build for disposable emulator tests only.
set -euo pipefail
sdk=${ANDROID_HOME:?}
bt=$sdk/build-tools/36.0.0
jar=$sdk/platforms/android-37.0/android.jar
out=$PWD/testgame/build/pair
mkdir -p "$out"
work=$(mktemp -d "$out/build.XXXXXX")
keytool -genkeypair -keystore "$work/test.jks" -storepass android -alias fixture -keyalg RSA -validity 30 -dname CN=Disposable
entry=SessionGame
modes=(original session signature version changed)
if [[ ${1:-} == single-profile ]]; then
  entry=ProfileGame
  modes=(single signature version changed)
fi
java -m jdk.compiler/com.sun.tools.javac.Main -source 17 -target 17 -classpath "$jar" -d "$work/classes" testgame/src/main/java/dev/modkit/fixture/*.java "tools/fixture/${entry}.java"
"$bt/d8" --min-api 26 --lib "$jar" --output "$work" "$work"/classes/dev/modkit/fixture/*.class
keytool -genkeypair -keystore "$work/other.jks" -storepass android -alias other -keyalg RSA -validity 30 -dname CN=Negative
for mode in "${modes[@]}"; do
  key=test
  version=1
  if [[ $mode == signature ]]; then key=other; fi
  if [[ $mode == version ]]; then version=2; fi
  pkg=dev.modkit.fixture
  activity=GameActivity
  endpoint=""
  if [[ $entry == ProfileGame ]]; then
    endpoint='<activity android:name="dev.modkit.fixture.ProfileGame$Configured" android:exported="true" android:permission="io.github.ffenuss.modkit.test.permission.OWNED_DISPLAY"><meta-data android:name="dev.modkit.fixture.DISPLAY" android:value="v1.large-text"/></activity>'
    activity=ProfileGame
  elif [[ $mode != original ]]; then
    pkg+=.session
    activity=SessionGame
  fi
  cat > "$work/AndroidManifest.xml" <<XML
<manifest xmlns:android="http://schemas.android.com/apk/res/android" package="$pkg" android:versionCode="$version">
<uses-sdk android:minSdkVersion="26" android:targetSdkVersion="36"/>
<queries><package android:name="dev.modkit.fixture"/><package android:name="io.github.ffenuss.modkit.test"/></queries>
<application android:debuggable="true" android:allowBackup="false" android:label="$activity">
$endpoint
<activity android:name="dev.modkit.fixture.$activity" android:exported="true">
<intent-filter><action android:name="android.intent.action.MAIN"/><category android:name="android.intent.category.LAUNCHER"/></intent-filter>
</activity></application></manifest>
XML
  "$bt/aapt2" link -I "$jar" --manifest "$work/AndroidManifest.xml" -o "$work/raw.apk"
  (cd "$work" && zip -q raw.apk classes.dex)
  if [[ $mode == changed ]]; then
    (cd "$work" && echo changed > marker && zip -q raw.apk marker)
  fi
  "$bt/zipalign" -f 4 "$work/raw.apk" "$work/aligned.apk"
  "$bt/apksigner" sign --ks "$work/$key.jks" --ks-pass pass:android --out "$out/$mode.apk" "$work/aligned.apk"
  "$bt/apksigner" verify "$out/$mode.apk"
done
if [[ $entry == ProfileGame ]]; then
  # The ephemeral key stays under ignored build output, never in an asset.
  cp "$work/test.jks" "$out/ci-only.jks"
fi
