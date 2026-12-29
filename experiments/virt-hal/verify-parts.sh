set -euo pipefail
export PATH="$PWD/ota/bin:$PATH"
cat ref/system/system/etc/selinux/plat_file_contexts target/vendor/etc/selinux/vendor_file_contexts > virt.fc
./checkfc linked.bin virt.fc
mkfs.erofs -T 1725148800 -U 053443b8-622b-440b-83cd-cc320ffe3505 --mount-point=/vendor --file-contexts=virt.fc --force-uid=0 --force-gid=0 images/vendor.img target/vendor
/usr/bin/fsck.erofs images/vendor.img
sha256sum images/*.img | tee report/unsigned.txt
umask 077
keys=$(mktemp -d)
openssl genpkey -algorithm RSA -pkeyopt rsa_keygen_bits:4096 -out "$keys/test.pem" 2>/dev/null
openssl pkey -in "$keys/test.pem" -pubout -out "$keys/pub.pem"
sign=(--algorithm SHA256_RSA4096 --key "$keys/test.pem")
for name in init_boot vendor_boot;do
 avbtool add_hash_footer --partition_name "$name" --partition_size 67108864 --image "images/$name.img" "${sign[@]}"
done
avbtool add_hashtree_footer --hash_algorithm sha256 --partition_name vendor --partition_size 67108864 --image images/vendor.img "${sign[@]}"
for p in init_boot vendor_boot vendor; do
 avbtool verify_image --image "images/$p.img" --key "$keys/pub.pem"
done | tee report/partition-verify.txt
sha256sum images/*.img "$keys/pub.pem" | tee report/partial.txt
for name in system system_ext product system_dlkm;do ln -s "$PWD/partitions/$name.img" "images/$name.img";done
python3 layout.py --reserve-boot
