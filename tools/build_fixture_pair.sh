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
  modes=(single catalog signature version changed absent_contract invalid_contract reader reader2 reader3 reader4 reader_wrong)
fi
contract=app/src/main/java/io/github/ffenuss/modkit/space/DisplayContract.java
compile_apk() {
  local target=$1
  shift
  mkdir -p "$work/$target/classes"
  java -m jdk.compiler/com.sun.tools.javac.Main -source 17 -target 17 -classpath "$jar" -d "$work/$target/classes" "$@"
  "$bt/d8" --min-api 26 --lib "$jar" --output "$work/$target" $(find "$work/$target/classes" -name '*.class')
}
shared=()
if [[ $entry == ProfileGame ]]; then
  shared=("$contract" "$(dirname "$contract")/ManagedProfile.java" tools/fixture/DisplayReceiver.java)
  java -m jdk.compiler/com.sun.tools.javac.Main -d "$work/checks" "$contract" "$(dirname "$contract")/ReaderReview.java" "$(dirname "$contract")/ReaderFile.java" "$(dirname "$contract")/Variant.java" "$(dirname "$contract")/ProfileChoice.java" tools/fixture/{ContractChecks,ReviewChecks,FileChecks,ProfileChoiceChecks}.java
  java -cp "$work/checks" ProfileChoiceChecks
  java -cp "$work/checks" FileChecks
  java -cp "$work/checks" ContractChecks
  java -cp "$work/checks" io.github.ffenuss.modkit.space.ReviewChecks
  compile_apk reader tools/fixture/Reader.java "${shared[@]}"
fi
if [[ $entry == ProfileGame ]]; then
  compile_apk game tools/fixture/ProfileGame.java "${shared[@]}"
else
  compile_apk game testgame/src/main/java/dev/modkit/fixture/*.java "tools/fixture/${entry}.java"
fi
keytool -genkeypair -keystore "$work/other.jks" -storepass android -alias other -keyalg RSA -validity 30 -dname CN=Negative
for mode in "${modes[@]}"; do
  key=test
  version=1
  if [[ $mode == signature ]]; then key=other; fi
  if [[ $mode == version ]]; then version=2; fi
  pkg=dev.modkit.fixture
  activity=GameActivity
  endpoint=""
  target=game
  if [[ $entry == ProfileGame ]]; then
    pkg=dev.modkit.guide.game
    activity=ProfileGame
    spec='v1:1:textSp:int:28'
    if [[ $mode == reader* ]]; then
      pkg=dev.modkit.guide.reader
      activity=Reader
      target=reader
      case "$mode" in
        reader2) version=2 ;;
        reader3) version=3 ;;
        reader4) version=4 ;;
        reader_wrong) version=2; key=other ;;
      esac
      spec="v2:$version:theme:enum:night:textSp:int:24"
      if [[ $mode == reader3 ]]; then spec='v3:3:unknown:enum:night'; fi
      if [[ $mode == reader4 ]]; then spec='v2:4:theme:enum:sepia:textSp:int:30'; fi
    fi
    if [[ $mode == invalid_contract ]]; then spec='v1:1:textSp:int:999'; fi
    if [[ $mode == catalog ]]; then pkg=dev.modkit.catalogsample; fi
    if [[ $mode != absent_contract && $mode != catalog ]]; then
      endpoint=$(cat <<XML
<activity android:name="$pkg.$activity\$Configured" android:taskAffinity="$pkg.configured" android:exported="true" android:permission="io.github.ffenuss.modkit.guide.permission.OWNED_DISPLAY">
<meta-data android:name="dev.modkit.optin.DISPLAY" android:value="$spec"/>
</activity>
XML
)
    fi
  elif [[ $mode != original ]]; then
    pkg+=.session
    activity=SessionGame
  fi
  namespace=dev.modkit.fixture
  host=io.github.ffenuss.modkit.test
  label=$activity
  if [[ $entry == ProfileGame ]]; then
    namespace=dev.modkit.guide.game
    host=io.github.ffenuss.modkit.guide
    label="Testgame Старт"
    if [[ $mode == reader* ]]; then namespace=$pkg; label="Reader Старт"; fi
    if [[ $mode == catalog ]]; then label="Пример без настроек"; fi
  fi
  cat > "$work/AndroidManifest.xml" <<XML
<manifest xmlns:android="http://schemas.android.com/apk/res/android" package="$pkg" android:versionCode="$version">
<uses-sdk android:minSdkVersion="26" android:targetSdkVersion="36"/>
<queries><package android:name="dev.modkit.fixture"/><package android:name="$host"/></queries>
<application android:debuggable="true" android:allowBackup="false" android:label="$label">
$endpoint
<activity android:name="$namespace.$activity" android:exported="true">
<intent-filter><action android:name="android.intent.action.MAIN"/><category android:name="android.intent.category.LAUNCHER"/></intent-filter>
</activity></application></manifest>
XML
  "$bt/aapt2" link -I "$jar" --manifest "$work/AndroidManifest.xml" -o "$work/raw.apk"
  zip -qj "$work/raw.apk" "$work/$target/classes.dex"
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
