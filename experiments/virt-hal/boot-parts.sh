set -euo pipefail
export PATH="$PWD/ota/bin:$PATH"
mkdir -p images first/first_stage_ramdisk report
unzip -j sdk.zip '*/ramdisk.img'
echo '4fc822b7d5367835bbfa7115fe0b6bed44e2630b3f0612645d2069f415462235  ramdisk.img' | sha256sum -c -
lz4 -dc ramdisk.img >ramdisk.cpio
cpio -i --to-stdout init <ramdisk.cpio >guest-init
file guest-init
readelf -h guest-init | grep AArch64
if readelf -l guest-init | grep INTERP; then exit 1;fi
install -m644 bsp/fstab.virt first/first_stage_ramdisk/
mkbootfs first | lz4 -l -c >vendor.cpio.lz4
mkbootimg --header_version 4 --ramdisk ramdisk.img --output images/init_boot.img
mkbootimg --header_version 4 --pagesize 4096 --vendor_ramdisk vendor.cpio.lz4 --vendor_boot images/vendor_boot.img
for name in init_boot vendor_boot;do
 unpack_bootimg --boot_img "images/$name.img" --out "unpacked-$name"
 ls "unpacked-$name"
done
sha256sum images/* guest-init bsp/fstab.virt | tee report/boot-inputs.txt
for name in system product system_ext system_dlkm;do
 avbtool verify_image --image "partitions/$name.img"
done
cmp ramdisk.img unpacked-init_boot/ramdisk
lz4 -dc unpacked-vendor_boot/vendor_ramdisk00 | cpio -i --to-stdout first_stage_ramdisk/fstab.virt | cmp - bsp/fstab.virt
cmp bsp/fstab.virt target/vendor/etc/fstab.virt
