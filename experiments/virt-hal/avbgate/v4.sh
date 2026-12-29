# Sourced by build.sh only in the isolated verify-only V4 job.
mkdir -p gki ram
for file in mkbootimg.py gki/generate_gki_certificate.py; do
    curl --retry 3 -fsSL "https://android.googlesource.com/platform/system/tools/mkbootimg/+/refs/tags/android-15.0.0_r1/$file?format=TEXT" | base64 -d > "$file"
    sha256sum "$file"
done
echo '37d84b3d162e0bc62e36c1f4e1c63c85ea0caa9f29be023eb2f8efe006ad948c  mkbootimg.py' | sha256sum -c -
echo '6ee0b2e3c3323ae8fccf326bf9a526451eac977005efabf7d129b3063bcfb945  gki/generate_gki_certificate.py' | sha256sum -c -
echo 'ModKit v4 fixture only' > ram/marker
(cd ram && echo marker | cpio -o -H newc) >rd.cpio
qemu-system-aarch64 -machine virt,secure=on,dumpdtb=virt.dtb -cpu cortex-a57 -m 512 -nodefaults -display none
python3 mkbootimg.py --header_version 4 --kernel pass.bin --output boot.img
python3 mkbootimg.py --header_version 4 --ramdisk rd.cpio --output init_boot.img
python3 mkbootimg.py --header_version 4 --vendor_ramdisk rd.cpio --dtb virt.dtb --vendor_boot vendor_boot.img
truncate -s 12M assets/good.raw
args=()
i=1
for n in boot init_boot vendor_boot vbmeta; do
    sgdisk -n "$i:$((4096*i)):+2M" -c "$i:$n" assets/good.raw
    if [[ "$n" != vbmeta ]]; then
        python3 avbtool.py add_hash_footer --image "$n.img" --partition_name "$n" --partition_size 2097152 --salt aabbccdd --hash_algorithm sha256 --do_not_append_vbmeta_image --output_vbmeta_image "$n.desc"
        args+=(--include_descriptors_from_image "$n.desc")
    else
        python3 avbtool.py make_vbmeta_image "${args[@]}" --algorithm SHA256_RSA4096 --key "$keys/root.pem" --rollback_index 9 --output vbmeta.img
        python3 avbtool.py verify_image --image vbmeta.img --key "$keys/root.pem"
    fi
    dd if="$n.img" of=assets/good.raw bs=512 seek=$((4096*i)) conv=notrunc status=none
    i=$((i+1))
done
for i in 1 2 3; do
    cp assets/good.raw "assets/m$i.raw"
    printf '\377' | dd of="assets/m$i.raw" bs=1 seek=$((2097152*i+4096)) conv=notrunc status=none
done
sha256sum assets/* root.bin *.img
python3 linux.py v4
