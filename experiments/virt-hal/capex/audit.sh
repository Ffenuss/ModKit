set -euo pipefail
sha256sum android.log
grep -iE 'bpfload|netbpf|tethering|decompress|mount_all|/data/apex|apexd.status|/data .*mount|vda11|init_user0|cannot connect to keymint' android.log | cut -c1-320 | head -120 || true
curl -fLsS --retry 2 --max-time 220 https://dl.google.com/android/repository/sys-img/android/arm64-v8a-35_r02.zip -o sdk.zip
echo '1e6ae4fca6449c07278a333311f0ef29c5101d1e3e18ba48fbe9bd2dc5006926  sdk.zip' | sha256sum -c -
curl -fLsS --retry 2 --max-time 180 https://ci.android.com/builds/submitted/17174557/aosp_cf_x86_64_only_phone-userdebug/latest/raw/otatools.zip -o ota.zip
echo '94a1d7e36851598f730ddba6521d1631928ba3190fa1a089336113ddfbb82ecd  ota.zip' | sha256sum -c -
unzip -oq ota.zip -d ota
export PATH="$PWD/ota/bin:$PATH"
command -v fec
unzip -j sdk.zip '*/system.img'
dd if=system.img bs=1M skip=2 count=1544 of=super.raw status=none
mkdir partitions
ota/bin/lpunpack super.raw partitions
(cd partitions && sha256sum -c - <<'HASH'
1a171f85d536f86557e314eec4f713d35732657954a5725ac423ad51328debec  product.img
17d87f2b2e7262c8188e58cf5043996cf2d9ee578ce5ac49795116ef42479e75  system.img
edaf505a09c790152c93ee3468c7d8b4dd26fc9312ef69661c0eafc740b21fdd  system_dlkm.img
2ebbdd505f879ff7c5e52c014f7028fc59c754dce6941bcc22aa9b417fb35f83  system_ext.img
HASH
)

/usr/sbin/debugfs -R 'dump /system/apex/com.android.tethering.capex tether.capex' partitions/system.img
unzip -p tether.capex original_apex > tether.apex
unzip -p tether.apex apex_payload.img > payload.img
sha256sum tether.capex tether.apex payload.img
file payload.img
mkdir network rcs
/usr/sbin/debugfs -R 'rdump /system/etc/init rcs' partitions/system.img
/usr/sbin/debugfs -R 'rdump / network' payload.img
grep -rnEi 'netbpfload|bpfloader|load_bpf_programs|perform_apex_config|apexd.status activated' rcs network/etc --include='*.rc' || true
find network -iname '*bpf*' | head -40
file network/bin/netbpfload
test -s network/bin/netbpfload
sha256sum network/bin/netbpfload network/etc/netbpfload.35rc
grep -nE '^service |^ *override|reboot_on_failure' network/etc/netbpfload.35rc
grep -q '^service bpfloader /apex/com.android.tethering/bin/netbpfload' network/etc/netbpfload.35rc
grep -Eq '^ +override' network/etc/netbpfload.35rc
grep -nE 'mkdir /data/apex|restart apexd|perform_apex_config|trigger load_bpf_programs|trigger zygote-start' rcs/init/hw/init.rc
grep -iE 'read-only file system|/data/|decompress|apexd.status|keymint|/system/bin/false' android.log | cut -c1-210 | sed -n '1,24p'
