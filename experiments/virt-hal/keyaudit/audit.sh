set -euo pipefail
sha256sum android.log
grep -iE 'bpfload|netbpf|tethering|decompress|mount_all|/data/apex|apexd.status|/data .*mount|vda11|init_user0|cannot connect to keymint' android.log | cut -c1-320 | head -120 || true
curl -fLsS --retry 2 --max-time 220 https://dl.google.com/android/repository/sys-img/android/arm64-v8a-35_r02.zip -o sdk.zip
echo '1e6ae4fca6449c07278a333311f0ef29c5101d1e3e18ba48fbe9bd2dc5006926  sdk.zip' | sha256sum -c -

unzip -j sdk.zip '*/vendor.img'
dd if=vendor.img bs=1M skip=1 count=100 of=stock.ext4 status=none
sha256sum stock.ext4
mkdir stock
/usr/sbin/debugfs -R 'rdump / stock' stock.ext4
find stock -iname '*keymint*' -o -iname '*keymaster*' -o -iname '*gatekeeper*'
grep -rEn 'keymint|keymaster|gatekeeper|mount_all|on late-fs|on fs$' stock/etc/init stock/etc/vintf | head -80 || true
for f in stock/bin/hw/*key* stock/bin/hw/*gatekeeper*;do
    [[ -f $f ]] || continue
    sha256sum "$f"
    readelf -d "$f"|grep NEEDED
done
grep -iE 'mount_all|import .*init|could not import|hardware.*keymint|property.*hardware|fs_mgr|apexd:.*(fail|error)|apex.*decomp' android.log | tail -75 || true
