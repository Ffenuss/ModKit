set -euo pipefail
url=https://android.googlesource.com/platform/prebuilts/build-tools/+/refs/tags/android-15.0.0_r1/linux-x86
curl -fsSL --retry 3 "$url/bin/hidl-gen?format=TEXT" | base64 -d > hidl-gen
sha256sum hidl-gen
file hidl-gen
readelf -d hidl-gen | grep NEEDED || true
