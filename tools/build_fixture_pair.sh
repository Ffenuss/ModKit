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
java -m jdk.compiler/com.sun.tools.javac.Main -source 17 -target 17 -classpath "$jar" -d "$work/classes" testgame/src/main/java/dev/modkit/fixture/*.java tools/fixture/SessionGame.java
"$bt/d8" --min-api 26 --lib "$jar" --output "$work" "$work"/classes/dev/modkit/fixture/*.class
for mode in original session; do
  pkg=dev.modkit.fixture
  activity=GameActivity
  if [[ $mode == session ]]; then
    pkg+=.session
    activity=SessionGame
  fi
  cat > "$work/AndroidManifest.xml" <<XML
<manifest xmlns:android="http://schemas.android.com/apk/res/android" package="$pkg" android:versionCode="1">
<uses-sdk android:minSdkVersion="26" android:targetSdkVersion="36"/>
<queries><package android:name="dev.modkit.fixture"/></queries>
<application android:debuggable="true" android:allowBackup="false" android:label="$mode">
<activity android:name="dev.modkit.fixture.$activity" android:exported="true">
<intent-filter><action android:name="android.intent.action.MAIN"/><category android:name="android.intent.category.LAUNCHER"/></intent-filter>
</activity></application></manifest>
XML
  "$bt/aapt2" link -I "$jar" --manifest "$work/AndroidManifest.xml" -o "$work/raw.apk"
  (cd "$work" && zip -q raw.apk classes.dex)
  "$bt/zipalign" -f 4 "$work/raw.apk" "$work/aligned.apk"
  "$bt/apksigner" sign --ks "$work/test.jks" --ks-pass pass:android --out "$out/$mode.apk" "$work/aligned.apk"
  "$bt/apksigner" verify "$out/$mode.apk"
done
