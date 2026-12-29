set -euo pipefail
cd ../virt-ack
sudo apt-get update -qq
sudo apt-get install -y clang-18 lld-18 llvm-18 flex bison bc libssl-dev libelf-dev dwarves zstd
curl -fLsS --retry 2 --max-time 210 https://codeload.github.com/aosp-mirror/kernel_common/tar.gz/3883774301afca050e47c8c864fcdc74ee0116ea -o ack.tar.gz
sed '/^df -B1/,$d' board.sh | bash
echo '7e9c26f6b493ce274ccd0444b86eb4efa9d114cd8a0b7bc1166638060f216c3f  virt.config' | sha256sum -c -
