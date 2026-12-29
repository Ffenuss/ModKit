set -euo pipefail
curl -fLsS --retry 2 --max-time 180 https://ci.android.com/builds/submitted/17174557/aosp_cf_x86_64_only_phone-userdebug/latest/raw/otatools.zip -o ota.zip
sha256sum ota.zip
unzip -Z1 ota.zip | grep -E 'checkvintf|lpunpack|simg2img|deapexer|debugfs|lib(vintf|hidl|base)\.so|assemble_vintf' || true
curl -fLsS --retry 2 --max-time 220 https://dl.google.com/android/repository/sys-img/android/arm64-v8a-35_r02.zip -o sdk.zip
echo '1e6ae4fca6449c07278a333311f0ef29c5101d1e3e18ba48fbe9bd2dc5006926  sdk.zip' | sha256sum -c -
unzip -j sdk.zip '*/system.img' '*/vendor.img'
for i in system.img vendor.img; do
  file "$i"
  sfdisk -d "$i" | head -35
done
