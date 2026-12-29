#!/bin/bash
set -euo pipefail
sudo timeout 240 apt-get -o Acquire::Retries=2 -o Acquire::http::Timeout=20 update -qq
sudo timeout 240 apt-get -o Acquire::Retries=2 -o Acquire::http::Timeout=20 install -y --no-install-recommends gcc-aarch64-linux-gnu qemu-system-arm flex bison libssl-dev libgnutls28-dev python3-pyelftools swig gdisk xxd cpio
git clone -q --depth 1 -b v2025.01 https://github.com/u-boot/u-boot.git fw
test "$(git -C fw rev-parse HEAD)" = 6d41f0a39d6423c8e57e92ebbe9f8c0333a63f72
curl -fsSL --retry 3 'https://android.googlesource.com/platform/external/avb/+/refs/tags/android-15.0.0_r1/avbtool.py?format=TEXT' | base64 -d > avbtool.py
echo '78a50c8620985709f2e131cf948dcd66ecc43f09ed735e09d75751a7e21e4eb8  avbtool.py' | sha256sum -c -
keys=$(mktemp -d)
trap 'rm -f "$keys/root.pem" "$keys/other.pem"' EXIT
for k in root other; do openssl genrsa -out "$keys/$k.pem" 4096; done
mkdir assets
python3 avbtool.py extract_public_key --key "$keys/root.pem" --output root.bin
for pair in pass:7 fail:6; do
    n=${pair%:*}
    printf 'mov w1,#%s\nmul w0,w0,w1\nret\n.balign 4096,0\n' "${pair#*:}" | aarch64-linux-gnu-as -o "$n.o" -
    aarch64-linux-gnu-objcopy -O binary "$n.o" "$n.bin"
    test "$(stat -c%s "$n.bin")" = 4096
done
for f in root.bin pass.bin fail.bin; do xxd -i "$f"; done > fw/common/root.h
cp gate.c fw/common/
if [[ ${V4:-0} == 1 ]]; then echo 'CFLAGS_gate.o += -DPROBE_V4' >> fw/common/Makefile; fi
echo 'obj-y += gate.o' >> fw/common/Makefile
sed -i '/^\s*cli_init();/a\	extern void virt_gate(void); virt_gate();' fw/common/main.c
export CROSS_COMPILE=aarch64-linux-gnu- SOURCE_DATE_EPOCH=1735689600
make -C fw qemu_arm64_defconfig
printf 'CONFIG_ANDROID_BOOT_IMAGE=y\nCONFIG_LIBAVB=y\nCONFIG_PARTITION_UUIDS=y\n' >> fw/.config
make -C fw olddefconfig
make -C fw -j4 >build.log
cp fw/u-boot.bin assets/rom.bin
if [[ ${V4:-0} == 1 ]]; then source v4.sh; exit 0; fi
truncate -s 4M template.raw
sgdisk --clear -U 11111111-2222-4333-8444-555555555555 -n 1:2048:+1M -c 1:boot -u 1:11111111-2222-4333-8444-555555555556 -n 2:4096:+1M -c 2:vbmeta -u 2:11111111-2222-4333-8444-555555555557 template.raw
image() {
    cp "$2.bin" boot.img
    python3 avbtool.py add_hash_footer --image boot.img --partition_name boot --partition_size 1048576 --salt aabbccdd --hash_algorithm sha256 --do_not_append_vbmeta_image --output_vbmeta_image descriptor
    python3 avbtool.py make_vbmeta_image --include_descriptors_from_image descriptor --algorithm SHA256_RSA4096 --key "$keys/$3.pem" --rollback_index "$4" --output vbmeta.img
    python3 avbtool.py verify_image --image vbmeta.img --key "$keys/$3.pem"
    cp template.raw "assets/$1.raw"
    dd if=boot.img of="assets/$1.raw" bs=512 seek=2048 conv=notrunc status=none
    dd if=vbmeta.img of="assets/$1.raw" bs=512 seek=4096 conv=notrunc status=none
}
image good pass root 9
image repeat pass root 9
cmp assets/good.raw assets/repeat.raw
image wrong pass other 9
image old pass root 2
image prior pass root 8
image failed fail root 9
cp assets/good.raw assets/bad.raw
printf '\377' | dd of=assets/bad.raw bs=1 seek=1048576 conv=notrunc status=none
sha256sum root.bin assets/*
python3 linux.py
