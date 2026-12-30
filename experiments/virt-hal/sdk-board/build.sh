set -euo pipefail
work=$PWD
mkdir sdk-product
cd sdk-product
base=https://android.googlesource.com
git -c http.version=HTTP/1.1 clone --depth 1 -q --filter=blob:none --sparse -b android-15.0.0_r1 "$base/device/generic/goldfish"
git -C goldfish sparse-checkout set provision
test "$(git -C goldfish rev-parse HEAD)" = bf456f45b33733b943cbd32bc8f8967240232963
cp goldfish/provision/EmulatorProvisonLib/src/com/android/sdksetup/ProvisionActivity.java .
cp goldfish/provision/SdkSetup/src/com/android/sdksetup/DefaultActivity.java .
cp goldfish/provision/SdkSetup/AndroidManifest.xml .
curl -fsSL --retry 2 "$base/platform/prebuilts/sdk/+/refs/tags/android-15.0.0_r1/35/system/android.jar?format=TEXT" | base64 -d >system.jar
sha256sum -c - <<'EOF'
ec648d55442d0a4b465c129ce124200a6ca7ce25351beacb96047739114058e4  system.jar
7dd05fec8521f36e56749b0fb95a624a5faadf174af039f3aff378f5b57dcd30  ProvisionActivity.java
6319193eee93edb749fa55307d1b72e572be78852b4741c61cff02da22dc0799  DefaultActivity.java
EOF
python3 "$work/sdk-board/product.py"
export PATH="$ANDROID_HOME/build-tools/35.0.0:$PATH"
mkdir classes
javac --release 11 -cp system.jar -d classes *.java
d8 --min-api 35 --lib system.jar --output . $(find classes -name '*.class')
aapt2 link --min-sdk-version 35 --target-sdk-version 35 -I "$ANDROID_HOME/platforms/android-35/android.jar" --manifest AndroidManifest.xml -o uns.apk
zip -q uns.apk classes.dex
zipalign 4 uns.apk aligned.apk
sha256sum *.java AndroidManifest.xml classes.dex

# AOSP public emulator test identity only. Never export this build or keys.
(
umask 077
sec=$(mktemp -d)
trap 'rm -f "$sec/platform.pk8" "$sec/platform.x509.pem"' EXIT
for f in platform.x509.pem platform.pk8; do
 curl -fsSL --retry 2 "$base/platform/build/+/refs/tags/android-15.0.0_r1/target/product/security/$f?format=TEXT" | base64 -d >"$sec/$f"
done
apksigner sign --key "$sec/platform.pk8" --cert "$sec/platform.x509.pem" --out board.apk aligned.apk
)
apksigner verify --print-certs board.apk | grep -F 'SHA-256 digest: c8a2e9bccf597c2fb6dc66bee293fc13f2fc47ec77bc6b2b0d52c11f51192ab8'
sha256sum board.apk
