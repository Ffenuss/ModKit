#!/usr/bin/env bash
set -euo pipefail
zip=arm64-v8a-35_r02.zip
curl -fsSL --retry 2 "https://dl.google.com/android/repository/sys-img/android/$zip" -o "$zip"
echo "1e6ae4fca6449c07278a333311f0ef29c5101d1e3e18ba48fbe9bd2dc5006926  $zip" | sha256sum -c -
mkdir aosp
unzip -j "$zip" '*/kernel-ranchu' '*/ramdisk.img' '*/system.img' '*/vendor.img' -d aosp
cd aosp
gzip -dc kernel-ranchu > kernel
file *
wc -c *
sha256sum * | tee ../inputs.sha256
for disk in system.img vendor.img; do
    fdisk -l "$disk" || true
done
