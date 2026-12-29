set -euo pipefail
echo '3862e62370033f16c2877f6e2105677838900aecff825e095b14be51c4f60c7f  ../virt-ack/Image' | sha256sum -c -
python3 - <<'PY'
import pathlib,zlib
data=pathlib.Path('../virt-ack/Image').read_bytes()
pathlib.Path('virt-v1.config').write_bytes(zlib.decompress(data[data.index(b'IKCFG_ST')+8:],31))
PY
echo '7e9c26f6b493ce274ccd0444b86eb4efa9d114cd8a0b7bc1166638060f216c3f  virt-v1.config' | sha256sum -c -
grep -x CONFIG_VIRTIO_BLK=y virt-v1.config
export GIT_HTTP_VERSION=HTTP/1.1
bash repro-graphics.sh
mkdir -p images report/public
# SDK software implementation uses the standard Gatekeeper domain.
echo '/vendor/bin/hw/android\.hardware\.gatekeeper@1\.0-service\.software u:object_r:hal_gatekeeper_default_exec:s0' >> bsp/sepolicy/file_contexts
grep -E 'CONFIG_(DM_DEFAULT_KEY|FS_ENCRYPTION|FS_VERITY|BLK_INLINE_ENCRYPTION|DM_CRYPT)=' virt-v1.config
cat ref/vendor/etc/init/hw/init.ranchu.rc | sed -n '1,10p'
/usr/bin/dd if=vendor.img bs=1M skip=1 count=100 of=stock.ext4 status=none
echo '18db155908e85dd933cf2097bf9fa06469a30741f7fc38cb9e9bbbc467cf11d2  stock.ext4' | sha256sum -c -
sha256sum stock.ext4 partitions/vendor.img
stat -c '%s %n' stock.ext4 partitions/vendor.img
cmp stock.ext4 partitions/vendor.img || echo 'comparing installed service inputs individually to raw SDK partition'
mkdir stock
/usr/sbin/debugfs -R 'rdump / stock' stock.ext4 2>stock-extract.log
diff -qr stock ref/vendor | head -15 || true
sed '/^# Only copy transitive/i exec(compile(Path("storage/install.py").read_text(), "storage/install.py", "exec"))' vendor-v1.py > with-storage.py
sed -i '/^\/dev\/block\/by-name\/userdata /s/,latemount,/,latemount,formattable,/' bsp/fstab.virt
grep -F 'latemount,formattable,quota,fileencryption=' bsp/fstab.virt
sed -n '/^git rev-parse HEAD$/,/^test "$full" = 0$/p; /^cat ref\/system\/system\/etc\/selinux\/plat_file_contexts/,/^\/usr\/bin\/fsck.erofs/p' trust-v1.sh > vendor-only.sh
sed -i 's/python3 vendor-v1.py/python3 with-storage.py/' vendor-only.sh
bash -eu -o pipefail vendor-only.sh
grep -Ei 'keymint|gatekeeper|keymaster' target/vendor/etc/selinux/vendor_file_contexts
sha256sum target/vendor/etc/fstab.virt
sha256sum images/vendor.img
