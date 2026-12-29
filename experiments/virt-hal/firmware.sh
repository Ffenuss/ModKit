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
grep -E 'AVB|ANDROID|VIRTIO|OPTEE' .config
grep -nE 'rollback|validate_vbmeta_public_key|avb_pubkey|OPTEE' common/avb_verify.c | head -35
make -j4 >build.log
sha256sum u-boot.bin
{ sleep 1; printf '\r\nvirtio scan\npart list virtio 0\nbootmeth list\nhelp avb\n'; sleep 6; } | timeout 15 qemu-system-aarch64 -M virt -cpu cortex-a57 -m 1024 -bios u-boot.bin -nographic -net none -monitor none -drive if=none,file=../images/a.raw,format=raw,readonly=on,id=d -device virtio-blk-pci,drive=d >serial.log 2>&1 || test $? = 124
cat serial.log
grep -q userdata serial.log
