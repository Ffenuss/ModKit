set -euo pipefail
abi=$1
"$ANDROID_HOME/cmdline-tools/latest/bin/sdkmanager" "platforms;android-36" "build-tools;36.0.0"
export PATH=$ANDROID_HOME/build-tools/36.0.0:$PATH
sdk="$ANDROID_HOME/platforms/android-36/android.jar"
mkdir -p "lib/$abi" classes
src=../../qemu/libvirtprobe.so
if [ "$abi" = arm64-v8a ]; then src=../../qemu/arm.so; fi
cp "$src" "lib/$abi/libvirtprobe.so"
sha256sum "$src"
cat > AndroidManifest.xml <<'EOF'
<manifest xmlns:android="http://schemas.android.com/apk/res/android" package="dev.modkit.pages">
<uses-sdk android:minSdkVersion="35" android:targetSdkVersion="36"/>
<application android:extractNativeLibs="true"><activity android:name=".Probe" android:exported="true"/></application></manifest>
EOF
javac --release 11 -cp "$sdk" -d classes Probe.java
d8 --min-api 35 --lib "$sdk" --output . classes/dev/modkit/pages/*.class
aapt2 link -I "$sdk" --manifest AndroidManifest.xml -o unsigned.apk
zip -q -0 unsigned.apk classes.dex lib/*/*.so
zipalign -P 16 -f 4 unsigned.apk aligned.apk
keytool -genkeypair -alias check -keystore "$RUNNER_TEMP/pages.p12" -keyalg RSA -storepass ephemeral -dname CN=Check
apksigner sign --ks "$RUNNER_TEMP/pages.p12" --ks-pass pass:ephemeral --out check.apk aligned.apk
apksigner verify check.apk
zipalign -c -P 16 -v 4 check.apk
python3 audit.py check.apk
