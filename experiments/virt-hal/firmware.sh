set -euo pipefail
git clone -q --depth 1 -b v2025.01 https://github.com/u-boot/u-boot.git firmware
mkdir images report
python3 layout.py --plan
cd firmware
test "$(git rev-parse HEAD)" = 6d41f0a39d6423c8e57e92ebbe9f8c0333a63f72
git grep -A9 -E '^config (AVB_VERIFY|OPTEE_TA_AVB|CMD_AVB|BOOTMETH_ANDROID|ANDROID_BOOT_IMAGE|OPTEE)$' -- '*Kconfig'
grep -nE 'key|mmc|blk_get|OPTEE' common/avb_verify.c | head -50
grep -nE 'avb|init_boot|vendor_boot|MMC' boot/bootmeth_android.c
grep -nE 'v4|header_version|init_boot' boot/image-android.c
qemu-system-aarch64 --version || true
