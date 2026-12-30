set -euo pipefail
mkdir proof
out=$PWD/proof
exec > >(tee "$out/kernel.txt") 2>&1
export LC_ALL=C TZ=UTC KBUILD_BUILD_VERSION=1 SOURCE_DATE_EPOCH=1725148800
set -euo pipefail
cd ../virt-ack
sudo apt-get update -qq
sudo apt-get install -y clang-18 lld-18 llvm-18 flex bison bc libssl-dev libelf-dev dwarves zstd gdisk cpio lz4
curl -fLsS --retry 2 --max-time 210 https://codeload.github.com/aosp-mirror/kernel_common/tar.gz/3883774301afca050e47c8c864fcdc74ee0116ea -o ack.tar.gz

sha256sum /usr/bin/{clang-18,ld.lld-18,pahole}
df -h .
src=kernel_common-3883774301afca050e47c8c864fcdc74ee0116ea
mkdir fresh
cp board.sh config.py virt.fragment fresh/
ln "$PWD/ack.tar.gz" fresh/ack.tar.gz
cd fresh
sed '/^df -B1/,$d' board.sh | bash
echo '7e9c26f6b493ce274ccd0444b86eb4efa9d114cd8a0b7bc1166638060f216c3f  virt.config' | sha256sum -c -
cd "$src"
export ARCH=arm64 LLVM=-18 KBUILD_BUILD_USER=modkit KBUILD_BUILD_HOST=ci KBUILD_BUILD_TIMESTAMP='2024-09-01 00:00:00 UTC'
scripts/config -e SND_VIRTIO -e DMABUF_HEAPS_SYSTEM
make olddefconfig
scripts/diffconfig ../virt.config .config
grep -x CONFIG_SND_VIRTIO=y .config
grep -x CONFIG_DMABUF_HEAPS_SYSTEM=y .config
make -j4 Image >../image.log || { tail ../image.log; exit 1; }
cp arch/arm64/boot/Image ../../Image
scripts/extract-ikconfig ../../Image >../embedded.config
cmp .config ../embedded.config
sha256sum ../../Image .config
