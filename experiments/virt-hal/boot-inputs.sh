set -euo pipefail
sudo apt-get update -qq && sudo apt-get install -y erofs-utils cpio lz4
bash archives.sh
bash reference.sh
ls ota/bin | grep -E 'avb|boot|mkfs|ext4|context|ramdisk|cpio'
unzip -Z1 sdk.zip | grep -E 'init|ramdisk|boot|vbmeta'
for img in partitions/*.img; do
 echo "$img"
 ota/bin/avbtool info_image --image "$img" | grep -E 'Algorithm|Partition Name|Flags:|Root Digest|Public key|Hash Algorithm|Tree Size' || true
done
find ref/system -name init -type f -exec file {} \;
unzip -j sdk.zip '*/ramdisk.img'
file ramdisk.img
sha256sum ramdisk.img
if file ramdisk.img | grep -qi gzip;then gzip -dc ramdisk.img >raw;else lz4 -dc ramdisk.img >raw;fi
cpio -it <raw | head -50 || true
