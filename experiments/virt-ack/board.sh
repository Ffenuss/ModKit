#!/bin/bash
# SPDX-License-Identifier: MIT
set -euo pipefail
echo '67c1da758751629804166918ef90042e7b5024f9bdc71b30a9204f5e125d4386  ack.tar.gz' | sha256sum -c -
tar xf ack.tar.gz
root=$PWD
cd kernel_common-3883774301afca050e47c8c864fcdc74ee0116ea
export ARCH=arm64 LLVM=-18 KBUILD_BUILD_USER=modkit KBUILD_BUILD_HOST=ci KBUILD_BUILD_TIMESTAMP='2024-09-01 00:00:00 UTC'
echo 'd6af88cb62a7739635d0316cc5ec0ff02893ccc48070ecc3e3257204c10f208c  arch/arm64/configs/gki_defconfig' | sha256sum -c -
make gki_defconfig
cp .config ../base.config
scripts/kconfig/merge_config.sh -m .config ../virt.fragment
make olddefconfig
cp .config ../virt.config
scripts/diffconfig ../base.config .config | tee ../delta
python3 ../config.py
make -s kernelrelease
df -B1 .
start=$SECONDS
if ! timeout 1800 make -j4 Image > ../compile.log 2>&1; then
    tail -25 ../compile.log
    grep -Ei 'error:|fatal|undefined symbol|not found|No rule to make|Killed' ../compile.log | tail -15 || true
    exit 1
fi
echo "IMAGE_SECONDS $((SECONDS-start))"
cp arch/arm64/boot/Image "$root/Image"
scripts/extract-ikconfig "$root/Image" > "$root/embedded.config"
cmp .config "$root/embedded.config"
du -sh .
cd "$root"
df -B1 .
sha256sum Image virt.config
wc -c Image
