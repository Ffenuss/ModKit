set -euo pipefail
sudo apt-get update -qq
sudo apt-get install -y gcc-aarch64-linux-gnu qemu-system-arm flex bison libssl-dev libgnutls28-dev python3-pyelftools swig gdisk
git clone -q --depth 1 -b v2025.01 https://github.com/u-boot/u-boot.git firmware
mkdir images report
python3 layout.py --plan
cd firmware
test "$(git rev-parse HEAD)" = 6d41f0a39d6423c8e57e92ebbe9f8c0333a63f72
export CROSS_COMPILE=aarch64-linux-gnu-
make qemu_arm64_defconfig
git grep -n avb_root_pub | cut -c1-120
python3 - <<'PY'
import pathlib as p, hashlib,re,subprocess
k=p.Path('../public-evidence/report/public/avb.avbpubkey').read_bytes()
assert len(k)==1032 and hashlib.sha256(k).hexdigest()=='0bdffe69eef1cba0d5613bd51664857ffccf17939226172838cd156e4578e644'
files=subprocess.check_output(['git','grep','-l','avb_root_pub']).decode().splitlines()
count=0
for f in files:
 path=p.Path(f)
 data,n=re.subn(r'avb_root_pub\s*\[[^]]*\]\s*=\s*\{[^}]*\}', 'avb_root_pub[] = {\n'+','.join(hex(x) for x in k)+'\n}',path.read_text())
 if n: path.write_text(data)
 count+=n
assert count==1
PY
for opt in MMC CMD_MMC TEE ARM_SMCCC OPTEE OPTEE_TA_AVB LIBAVB FASTBOOT AVB_VERIFY CMD_AVB ANDROID_BOOT_IMAGE BOOTMETH_ANDROID CMD_DM; do
 echo "CONFIG_$opt=y" >> .config
done
make olddefconfig
grep -E 'AVB|ANDROID|OPTEE|FASTBOOT|SMCCC|CONFIG_TEE' .config
git grep -A8 -E '^config (LIBAVB|FASTBOOT|TEE) >build.log
sha256sum u-boot.bin .config
python3 -c "assert open('u-boot.bin','rb').read().count(open('../public-evidence/report/public/avb.avbpubkey','rb').read())==1"
aarch64-linux-gnu-nm u-boot | grep -E 'rollback_index|avb_slot_verify|validate_vbmeta|optee_probe'
qemu-system-aarch64 --version
qemu-system-aarch64 -device help | grep -Ei 'rpmb|sdhci' || true
{ sleep 1; printf '\r\nvirtio scan\npart list virtio 0\nbootmeth list\nhelp avb\ndm uclass tee\nmmc list\n'; sleep 6; } | timeout 15 qemu-system-aarch64 -M virt -cpu cortex-a57 -m 1024 -bios u-boot.bin -nographic -net none -monitor none -drive if=none,file=../images/a.raw,format=raw,readonly=on,id=d -device virtio-blk-pci,drive=d >serial.log 2>&1 || test $? = 124
cat serial.log
for opt in OPTEE OPTEE_TA_AVB AVB_VERIFY CMD_AVB ANDROID_BOOT_IMAGE BOOTMETH_ANDROID; do grep -qx "CONFIG_$opt=y" .config; done
grep -q userdata serial.log
 -- '*Kconfig'
grep -nE 'init_boot|avb_ops|MMC|vendor_boot|requested_partitions' boot/bootmeth_android.c
sed -n '661,695p;740,761p' common/avb_verify.c
make -j4 >build.log
sha256sum u-boot.bin
{ sleep 1; printf '\r\nvirtio scan\npart list virtio 0\nbootmeth list\nhelp avb\n'; sleep 6; } | timeout 15 qemu-system-aarch64 -M virt -cpu cortex-a57 -m 1024 -bios u-boot.bin -nographic -net none -monitor none -drive if=none,file=../images/a.raw,format=raw,readonly=on,id=d -device virtio-blk-pci,drive=d >serial.log 2>&1 || test $? = 124
cat serial.log
grep -q userdata serial.log
