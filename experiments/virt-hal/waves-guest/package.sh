set -euo pipefail
(
cd waves-guest
"$ANDROID_HOME/cmdline-tools/latest/bin/sdkmanager" "platforms;android-35" "build-tools;35.0.0" >/dev/null
export PATH="$ANDROID_HOME/build-tools/35.0.0:$PATH"
(cd accepted
sha256sum -c - <<'HASH'
062f06ea3be4e942bb0a26d5c1059a55270a44b68cee19c5b708c77d85dfa5ab  Waves-2.0.apk
fbe045b4c4cfe7b575aa8d467118fffa9a81af893cc3223ed1184791f6c07f6e  ModKit-Waves-1.0.apk
HASH
for f in *.apk; do
 apksigner verify --print-certs "$f" | grep 'certificate SHA-256'
 aapt2 dump badging "$f" | grep -E '^package:|launchable-activity:'
done)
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
sed -i 's/d82a6420b72fdf34d58cc607ea853822a7fe0831c0c11bced5ad62d3d26d415a/4841b51acb6c1efd286419976fd8b0c2d116278db31469db51ac3a30a172269a/' mesa-bsp/install.py
cat waves-guest/add.py >> audio-product/install.py
# No allocator tmpfs metadata in this variant. Omit the older grant in CI staging.
sed -i '/^allow surfaceflinger hal_graphics_allocator_default_tmpfs:file/d' storage/virt_composer.te
sed -i 's/03619afd8be13db3dabfea3072c65759e276efa7335b7733ea39dcc7004ca918/885c1b09f219782f5babf6a43d8ab367398c04890e54e4f21c7dcae196304f6a/g' mesa-bsp/vendor.sh
sed -i 's/fda923781419a689ce9eaade3ea846f33857e14ace85bfefa4cba3f1ac5b6b0b/17988b65424e2ce3f54651081f0a3e1e26de237f9cabd9027ccaf781ab1da6d2/g;s/c21056bec1353651797a167ebc4bb36437aa0e52e27f0af10074e95d9a0fe531/91c5dd056eae5562c68cc989c15c0a5cc739e243241c88b6cf636568cd0b9ae9/g' audio-product/build.sh
sed -i 's/ro.sf.lcd_density=320/ro.sf.lcd_density=160/' mesa-bsp/install.py
bash audio-product/build.sh
grep -rE 'dalvik.vm.dex2oat64.enabled|ro.product.cpu.abilist64' ref/{vendor,system/system,product}/build.prop ref/product/etc/build.prop || true
