set -euo pipefail
"$ANDROID_HOME/cmdline-tools/latest/bin/sdkmanager" "platforms;android-35" "build-tools;35.0.0"
export PATH="$ANDROID_HOME/build-tools/35.0.0:$PATH"
jar="$ANDROID_HOME/platforms/android-35/android.jar"
mkdir -p src classes lib/x86_64
cp ../waves-product/*.java ../files-volume/Media.java src/
sed 's/dev.modkit.indexprobe/dev.modkit.waveshost/' ../index/Indices.java > src/Indices.java
cp ../../qemu/libvirtprobe.so lib/x86_64/
sha256sum assets/{good.raw,rom.bin} lib/x86_64/libvirtprobe.so
readelf -h lib/x86_64/libvirtprobe.so | grep Machine
strings lib/x86_64/libvirtprobe.so | grep -E '^virtio-(tablet|keyboard|blk)-pci$' || true
gzip -6nc assets/good.raw > Waves-System.gz
gzip -dc Waves-System.gz | cmp - assets/good.raw
sha256sum Waves-System.gz
stat -c %s Waves-System.gz
echo "package dev.modkit.waveshost; final class Pin {static final long PACKED_BYTES=$(stat -c %s Waves-System.gz)L,RAW_BYTES=$(stat -c %s assets/good.raw)L;static final String PACKED=\"$(sha256sum Waves-System.gz|cut -d' ' -f1)\";static final String ROM=\"$(sha256sum assets/rom.bin|cut -d' ' -f1)\", DISK=\"$(sha256sum assets/good.raw|cut -d' ' -f1)\";}" > src/Pin.java
javac --release 11 -cp "$jar" -d classes src/*.java
d8 --min-api 29 --lib "$jar" --output . classes/dev/modkit/waveshost/*.class
cp ../waves-host/AndroidManifest.xml .
aapt2 link -I "$jar" --manifest AndroidManifest.xml -o unsigned.apk

gzip -nc assets/rom.bin > assets/rom.gz
du -h assets/rom.gz
zip -q -0 unsigned.apk classes.dex assets/rom.gz
zip -q unsigned.apk lib/x86_64/libvirtprobe.so
zipalign -f 4 unsigned.apk aligned.apk
keytool -genkeypair -alias host -keyalg RSA -keystore "$RUNNER_TEMP/host.p12" -storepass ephemeral -dname CN=WavesHost
apksigner sign --ks "$RUNNER_TEMP/host.p12" --ks-pass pass:ephemeral --out Host.apk aligned.apk
apksigner verify --verbose Host.apk
aapt2 dump badging Host.apk | grep -E '^package:|launchable-activity:|native-code:'
sha256sum Host.apk
stat -c %s Host.apk
