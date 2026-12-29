set -euo pipefail
echo '3862e62370033f16c2877f6e2105677838900aecff825e095b14be51c4f60c7f  ../virt-ack/Image' | sha256sum -c -
python3 - <<'PY'
import pathlib,zlib
data=pathlib.Path('../virt-ack/Image').read_bytes()
pathlib.Path('virt-v1.config').write_bytes(zlib.decompress(data[data.index(b'IKCFG_ST')+8:],31))
PY
echo '7e9c26f6b493ce274ccd0444b86eb4efa9d114cd8a0b7bc1166638060f216c3f  virt-v1.config' | sha256sum -c -
grep -x CONFIG_VIRTIO_BLK=y virt-v1.config
bash repro-graphics.sh
mkdir -p images report/public
sed -n '/^git rev-parse HEAD$/,/^test "$full" = 0$/p; /^cat ref\/system\/system\/etc\/selinux\/plat_file_contexts/,/^\/usr\/bin\/fsck.erofs/p' trust-v1.sh > vendor-only.sh
bash -eu -o pipefail vendor-only.sh
sha256sum images/vendor.img
