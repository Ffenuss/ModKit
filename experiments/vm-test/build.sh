#!/usr/bin/env bash
set -euo pipefail
ndk="$ANDROID_HOME/ndk/27.2.12479018/toolchains/llvm/prebuilt/linux-x86_64/bin"
bt="$ANDROID_HOME/build-tools/35.0.0"
jar="$ANDROID_HOME/platforms/android-35/android.jar"
mkdir classes kit
javac -encoding UTF-8 -source 8 -target 8 -classpath "$jar" -d classes Main.java
"$bt/d8" --min-api 29 --lib "$jar" classes/org/modkit/vmtest/linux01/*.class
"$bt/aapt2" compile --dir res -o resources.zip
"$bt/aapt2" link -I "$jar" --manifest AndroidManifest.xml -o check.apk resources.zip
cp ../qemu/{linux.sh,sources,init.c} .
sed '/^mkdir qbuild/i cat "$src/guard.c" >> qemu-9.2.0/system/vl.c' ../qemu/build.sh > native.sh
bash linux.sh
for cpu in x86_64 aarch64; do
    abi=x86_64
    if [[ $cpu == aarch64 ]]; then abi=arm64-v8a; fi
    mkdir -p "lib/$abi"
    bash native.sh "$cpu" > "$cpu.log" 2>&1 || { tail -45 "$cpu.log"; exit 1; }
    elf="lib/$abi/libmklinux.so"
    "$ndk/llvm-strip" -o "$elf" "build-$cpu/qbuild/qemu-system-aarch64"
    "$ndk/llvm-readelf" -Whld "$elf" | grep -E 'Machine:|Requesting program interpreter|NEEDED|LOAD '
    "$ndk/llvm-readelf" -Wl "$elf" | awk '$1=="LOAD" && $NF!="0x4000" && $NF!="0x10000" {exit 1}'
    grep -aq MODKIT_OWNER "$elf"
done
"$bt/aapt2" link -I "$jar" --manifest AndroidManifest.xml -A assets -o unsigned.apk resources.zip
zip -q unsigned.apk classes.dex lib/*/*.so
"$bt/zipalign" -f -P 16 4 unsigned.apk aligned.apk
keytool -genkeypair -keystore "$RUNNER_TEMP/vmtest.p12" -storepass android -alias test -keyalg RSA -validity 365 -dname CN=ModKitVMTest
apk=kit/ModKit-VM-Test-1.0.apk
"$bt/apksigner" sign --ks "$RUNNER_TEMP/vmtest.p12" --ks-pass pass:android --out "$apk" aligned.apk
"$bt/apksigner" verify --verbose --print-certs "$apk" | tee kit/certificate.txt
"$bt/zipalign" -c -P 16 4 "$apk"
"$bt/aapt2" dump badging "$apk" > badging.txt
grep -E '^package:|^native-code:|^sdkVersion|^targetSdkVersion' badging.txt
grep -q "^package: name='org.modkit.vmtest.linux01'" badging.txt
if grep -E 'uses-permission|application-debuggable' badging.txt; then exit 1; fi
python3 - "$apk" <<'PY'
from pathlib import Path
import sys,zipfile,hashlib
with zipfile.ZipFile(sys.argv[1]) as z:
    allowed={'assets/Image','assets/init.cpio','lib/arm64-v8a/libmklinux.so','lib/x86_64/libmklinux.so'}
    assert {n for n in z.namelist() if n.startswith(('lib/','assets/'))}==allowed
    for name in sorted(allowed):
        b=z.read(name)
        assert b==Path(name).read_bytes()
        if name.endswith('.so'):
            assert int.from_bytes(b[18:20],'little')==(183 if 'arm64' in name else 62)
        print('Verified',name,len(b),hashlib.sha256(b).hexdigest())
PY
cp GUIDE.txt kit/
echo "$GITHUB_SHA" > kit/commit.txt
(cd kit && sha256sum *.apk | tee SHA256SUMS && wc -c *.apk)
