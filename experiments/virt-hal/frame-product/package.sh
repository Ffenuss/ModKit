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
sed -i 's/d82a6420b72fdf34d58cc607ea853822a7fe0831c0c11bced5ad62d3d26d415a/63cfe154cf686bfb9797ddb7b9acb48cc17b849677dc2d2b94c3401ca5bedcf8/' mesa-bsp/install.py
cat frame-product/add.py >> audio-product/install.py
cat frame-product/allocator-client.te >> storage/virt_composer.te
sed -i 's/ro.sf.lcd_density=320/ro.sf.lcd_density=160/' mesa-bsp/install.py
bash audio-product/build.sh
grep -rE 'dalvik.vm.dex2oat64.enabled|ro.product.cpu.abilist64' ref/{vendor,system/system,product}/build.prop ref/product/etc/build.prop || true
