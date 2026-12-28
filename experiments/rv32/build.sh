set -euo pipefail
bt="$ANDROID_HOME/build-tools/36.0.0"
sdk="$ANDROID_HOME/platforms/android-35/android.jar"
bin="$ANDROID_HOME/ndk/27.2.12479018/toolchains/llvm/prebuilt/linux-x86_64/bin"
base=https://raw.githubusercontent.com/cnlohr/mini-rv32ima/84858f58cb41899705e2ff2d6ee3b2d5c0795bfe
mkdir -p assets classes lib/{arm64-v8a,x86_64}
curl -fsSL --retry 2 "$base/mini-rv32ima/mini-rv32ima.h" -o mini-rv32ima.h
curl -fsSL --retry 2 "$base/LICENSE" -o assets/LICENSE
test "$(git hash-object mini-rv32ima.h)" = b66e989c660fd38e5612614d4a63f5da8bd807cb
test "$(git hash-object assets/LICENSE)" = af087948ac8b67f2e023588452424f9ef5d9463b
clang --target=riscv32-none-elf -march=rv32ima_zicsr -mabi=ilp32 -c guest.S -o guest.o
"$bin/ld.lld" -m elf32lriscv --no-relax -Ttext=0x80000000 --oformat=binary guest.o -o guest.bin
python3 - <<'PY'
from pathlib import Path
b=Path("guest.bin").read_bytes()
assert 0<len(b)<4096 and len(b)%4==0
Path("payload.h").write_text("static const unsigned char guest[]={"+",".join(map(str,b))+"};")
PY
sha256sum guest.bin
clang -O2 -fno-strict-aliasing host.c -o control
./control
for abi in arm64-v8a x86_64; do
  target=x86_64
  if [ "$abi" = arm64-v8a ]; then target=aarch64; fi
  so=lib/$abi/librvproof.so
  "$bin/${target}-linux-android29-clang" -O2 -fno-strict-aliasing -fPIC -shared -Wl,-z,max-page-size=16384 host.c -o "$so"
  "$bin/llvm-readelf" -h "$so" | grep Machine
done
javac --release 8 -cp "$sdk" -d classes Main.java
jar cf classes.jar -C classes .
"$bt/d8" --min-api 29 --lib "$sdk" classes.jar
"$bt/aapt2" link -I "$sdk" --manifest AndroidManifest.xml -A assets -o raw.apk
zip -0q raw.apk classes.dex lib/*/*.so
"$bt/zipalign" -P 16 -f 4 raw.apk aligned.apk
export PASS=$(openssl rand -hex 24)
key=$(mktemp -d)
trap 'rm -rf "$key"' EXIT
keytool -genkeypair -keystore "$key/test.jks" -alias test -keyalg RSA -storepass:env PASS -keypass:env PASS -validity 2 -dname CN=RVProof
"$bt/apksigner" sign --ks "$key/test.jks" --ks-pass env:PASS --out proof.apk aligned.apk
"$bt/apksigner" verify proof.apk
sha256sum proof.apk
