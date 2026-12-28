#!/usr/bin/env bash
set -euo pipefail
export ARCH=arm64 CROSS_COMPILE=aarch64-linux-gnu-
export KBUILD_BUILD_USER=modkit KBUILD_BUILD_HOST=ci KBUILD_BUILD_TIMESTAMP='2025-04-01 00:00:00 UTC'
curl --retry 2 -fsSLO https://cdn.kernel.org/pub/linux/kernel/v6.x/linux-6.12.19.tar.xz
echo 'd73bf057bec04434b169d1b61641936f7d0c97ceb923a281f32e35dd4dcc6531  linux-6.12.19.tar.xz' | sha256sum -c -
tar xf linux-6.12.19.tar.xz
aarch64-linux-gnu-gcc -Os -Wall -Werror -static -s -o init init.c
cd linux-6.12.19
make tinyconfig > ../config.log
for opt in ARCH_VIRT PRINTK MULTIUSER FUTEX POSIX_TIMERS BINFMT_ELF TTY SERIAL_AMBA_PL011 SERIAL_AMBA_PL011_CONSOLE ARM_AMBA BLOCK BLK_DEV VIRTIO_MENU VIRTIO_MMIO VIRTIO_BLK DEVTMPFS BLK_DEV_INITRD PROC_FS SYSFS SHMEM TMPFS ARM_PSCI_FW; do
    scripts/config -e "$opt"
done
make olddefconfig >> ../config.log
for opt in SERIAL_AMBA_PL011_CONSOLE VIRTIO_MMIO VIRTIO_BLK DEVTMPFS BLK_DEV_INITRD BINFMT_ELF; do
    grep "^CONFIG_$opt=y" .config || { grep -E 'VIRTIO|AMBA|BLK_DEV|TTY|SERIAL|ARM64' .config; exit 1; }
done
make -j4 Image usr/gen_init_cpio > ../linux.log || { tail -40 ../linux.log; exit 1; }
cd ..
mkdir -p assets
cp linux-6.12.19/arch/arm64/boot/Image assets/Image
cat > init.list <<EOF
dir /dev 0755 0 0
nod /dev/console 0600 0 0 c 5 1
file /init $PWD/init 0755 0 0
EOF
linux-6.12.19/usr/gen_init_cpio -t 1743465600 init.list > assets/init.cpio
wc -c assets/Image assets/init.cpio init
sha256sum assets/Image assets/init.cpio init linux-6.12.19/.config
