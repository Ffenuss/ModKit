#!/bin/bash
set -euo pipefail
sudo timeout 240 apt-get -o Acquire::Retries=2 -o Acquire::http::Timeout=20 update -qq
sudo timeout 240 apt-get -o Acquire::Retries=2 -o Acquire::http::Timeout=20 install -y --no-install-recommends gcc-aarch64-linux-gnu qemu-system-arm flex bison libssl-dev libgnutls28-dev python3-pyelftools swig gdisk xxd cpio lz4 e2fsprogs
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
python3 prepare.py
cp gate.c handoff.h fw/common/
V4=1
if [[ ${V4:-0} == 1 ]]; then echo 'CFLAGS_gate.o += -DPROBE_V4' >> fw/common/Makefile; fi
echo 'obj-y += gate.o' >> fw/common/Makefile
sed -i '/^\s*cli_init();/a\	extern void virt_gate(void); virt_gate();' fw/common/main.c
export CROSS_COMPILE=aarch64-linux-gnu- SOURCE_DATE_EPOCH=1735689600
make -C fw qemu_arm64_defconfig
printf 'CONFIG_ANDROID_BOOT_IMAGE=y\nCONFIG_LIBAVB=y\nCONFIG_PARTITION_UUIDS=y\n' >> fw/.config
sed -i 's/^CONFIG_SYS_MALLOC_LEN=.*/CONFIG_SYS_MALLOC_LEN=0xc000000/' fw/.config
echo CONFIG_ARMV8_SWITCH_TO_EL1=y >> fw/.config
make -C fw olddefconfig
grep -x CONFIG_ARMV8_SWITCH_TO_EL1=y fw/.config
grep -x CONFIG_CMD_BOOTI=y fw/.config
make -C fw -j4 >build.log
cp fw/u-boot.bin assets/rom.bin
# Sourced by build.sh only in the isolated verify-only V4 job.
mkdir -p gki ram
for file in mkbootimg.py gki/generate_gki_certificate.py; do
    curl --retry 3 -fsSL "https://android.googlesource.com/platform/system/tools/mkbootimg/+/refs/tags/android-15.0.0_r1/$file?format=TEXT" | base64 -d > "$file"
    sha256sum "$file"
done
echo '37d84b3d162e0bc62e36c1f4e1c63c85ea0caa9f29be023eb2f8efe006ad948c  mkbootimg.py' | sha256sum -c -
echo '6ee0b2e3c3323ae8fccf326bf9a526451eac977005efabf7d129b3063bcfb945  gki/generate_gki_certificate.py' | sha256sum -c -
curl -fLsS --retry 2 --max-time 220 https://dl.google.com/android/repository/sys-img/android/arm64-v8a-35_r02.zip -o sdk.zip
echo '1e6ae4fca6449c07278a333311f0ef29c5101d1e3e18ba48fbe9bd2dc5006926  sdk.zip' | sha256sum -c -
unzip -j sdk.zip '*/ramdisk.img'
echo '4fc822b7d5367835bbfa7115fe0b6bed44e2630b3f0612645d2069f415462235  ramdisk.img' | sha256sum -c -
lz4 -dc ramdisk.img >ramdisk.cpio
cpio -i --to-stdout init <ramdisk.cpio >guest-init
readelf -h guest-init | grep AArch64
if readelf -l guest-init | grep INTERP; then exit 1;fi
python3 generic.py
cpio -i --to-stdout init <generic.cpio | cmp - guest-init
lz4 -l -c generic.cpio > generic.lz4
mkdir ram/first_stage_ramdisk
cp ../bsp/fstab.virt ram/first_stage_ramdisk/
(cd ram && find first_stage_ramdisk | cpio -o -H newc) | lz4 -l -c >vendor.lz4
python3 mkbootimg.py --header_version 4 --kernel Image --output boot.img
python3 mkbootimg.py --header_version 4 --ramdisk generic.lz4 --output init_boot.img
python3 mkbootimg.py --header_version 4 --pagesize 4096 --vendor_ramdisk vendor.lz4 --vendor_boot vendor_boot.img
args=()
for p in boot:2048:96 init_boot:198656:24 vendor_boot:247808:4; do
    IFS=: read -r n start mb <<< "$p"
    python3 avbtool.py add_hash_footer --image "$n.img" --partition_name "$n" --partition_size "$((1048576*mb))" --salt aabbccdd --hash_algorithm sha256 --do_not_append_vbmeta_image --output_vbmeta_image "$n.desc"
    args+=(--include_descriptors_from_image "$n.desc")

done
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
mkdir payload
cd payload
for n in init_boot boot vendor_boot; do ln -s "../$n.img" .; done
cp ../../images/vendor.img .
python3 ../avbtool.py add_hashtree_footer --hash_algorithm sha256 --partition_name vendor --partition_size 67108864 --image vendor.img --algorithm SHA256_RSA4096 --key "$keys/root.pem"
for n in system product system_ext system_dlkm; do ln -s "../partitions/$n.img" .; done
for n in system product system_ext system_dlkm vendor; do
    python3 ../avbtool.py verify_image --image "$n.img"
    args+=(--include_descriptors_from_image "payload/$n.img")
done
cd ..
for k in other root; do
    python3 avbtool.py make_vbmeta_image "${args[@]}" --algorithm SHA256_RSA4096 --key "$keys/$k.pem" --rollback_index 9 --output "$k.vbmeta"
done
export PATH="${PATH#*:}"
cp root.vbmeta payload/vbmeta.img
python3 avbtool.py verify_image --image payload/vbmeta.img --key "$keys/root.pem"
python3 avbtool.py info_image --image payload/vbmeta.img | grep -E 'Partition Name|Rollback Index|Flags:'
truncate -s 64M payload/metadata.img
mkfs.ext4 -q -L metadata payload/metadata.img
ln -s ../assets payload/assets
(cd payload && python3 ../disk.py)
sha256sum assets/* root.bin guest-init generic.lz4
python3 observe.py
