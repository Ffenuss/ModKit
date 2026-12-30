set -euo pipefail
(
cd frame-product
"$ANDROID_HOME/cmdline-tools/latest/bin/sdkmanager" "platforms;android-35" "build-tools;35.0.0" >/dev/null
export PATH="$ANDROID_HOME/build-tools/35.0.0:$PATH"
jar="$ANDROID_HOME/platforms/android-35/android.jar"
mkdir classes
javac --release 11 -cp "$jar" -d classes Frame.java
d8 --min-api 29 --lib "$jar" --output . classes/dev/modkit/frame/*.class
aapt2 link -I "$jar" --manifest AndroidManifest.xml -o unsigned.apk
zip -q unsigned.apk classes.dex
zipalign -f 4 unsigned.apk aligned.apk
keytool -genkeypair -alias frame -keyalg RSA -keystore "$RUNNER_TEMP/frame.p12" -storepass ephemeral -dname CN=Frame
apksigner sign --ks "$RUNNER_TEMP/frame.p12" --ks-pass pass:ephemeral --out Frame.apk aligned.apk
apksigner verify --verbose Frame.apk
sha256sum Frame.apk
)
cat frame-product/add.py >> audio-product/install.py
bash audio-product/build.sh
grep -rE 'dalvik.vm.dex2oat64.enabled|ro.product.cpu.abilist64' ref/{vendor,system/system,product}/build.prop ref/product/etc/build.prop || true
