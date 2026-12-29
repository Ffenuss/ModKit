set -euo pipefail
export PATH="$PWD/ota/bin:$PATH"
sha256sum ../virt-ack/Image
echo '854747a33f3eaa4c81b4a86e18f2c8bdf0b6f2d4c9942935fce55d4a3158a8a7  ../virt-ack/Image' | sha256sum -c -
mkbootimg --header_version 4 --kernel ../virt-ack/Image --output images/boot.img
unpack_bootimg --boot_img images/boot.img --out unpacked-boot
cmp unpacked-boot/kernel ../virt-ack/Image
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
for name in boot init_boot vendor_boot;do
 avbtool add_hash_footer --partition_name "$name" --partition_size 67108864 --image "images/$name.img" "${sign[@]}"
done
avbtool add_hashtree_footer --hash_algorithm sha256 --partition_name vendor --partition_size 67108864 --image images/vendor.img "${sign[@]}"
args=()
for name in boot init_boot vendor_boot vendor system system_ext product system_dlkm;do
 if [[ -f partitions/$name.img && $name != vendor ]];then
   ln -s "$PWD/partitions/$name.img" "images/$name.img"
 else
   avbtool verify_image --image "images/$name.img" --key "$keys/pub.pem"
 fi
 args+=(--include_descriptors_from_image "images/$name.img")
done
avbtool make_vbmeta_image "${args[@]}" "${sign[@]}" --padding_size 4096 --output images/vbmeta.img
avbtool verify_image --image images/vbmeta.img --key "$keys/pub.pem" | tee report/verified.txt
avbtool info_image --image images/vbmeta.img >report/vbmeta.txt
sha256sum images/*.img "$keys/pub.pem" | tee report/signed.txt
python3 layout.py
