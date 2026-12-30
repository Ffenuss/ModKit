set -euo pipefail
# Run only after unpacking and validating all original SDK partition hashes.
src=partitions/system_ext.img
mkdir board
img=board/system_ext.img
export PATH="$PWD/ota/bin:$PATH"
command -v fec
apk=/priv-app/SdkSetup/SdkSetup.apk
debug=/usr/sbin/debugfs
python3 avbtool.py verify_image --image "$src"
$debug -R "dump $apk stock.apk" "$src"
echo '397a3d239ba3d049371230b29f05805adfb7873d4474ebebde568dac2c80665a  stock.apk' | sha256sum -c -
$debug -R "ls -l /priv-app/SdkSetup" "$src"
$debug -R "stat $apk" "$src"
$debug -R "ea_get -f board.context $apk security.selinux" "$src"
test -s board.context
cp --sparse=always "$src" "$img"
python3 avbtool.py erase_footer --image "$img"
# Only the unsigned staging filesystem, never the SDK input.
$debug -w -R "rm $apk" "$img"
$debug -w -R "write ../sdk-product/board.apk $apk" "$img"
$debug -w -R "set_inode_field $apk mode 0100644" "$img"
$debug -w -R "ea_set -f board.context $apk security.selinux" "$img"
$debug -R "ea_get -f result.context $apk security.selinux" "$img"
cmp board.context result.context
$debug -R "dump $apk result.apk" "$img"
cmp ../sdk-product/board.apk result.apk
/usr/sbin/e2fsck -fn "$img"
python3 avbtool.py add_hashtree_footer --image "$img" --partition_size 218103808 --partition_name system_ext --algorithm SHA256_RSA4096 --hash_algorithm sha256 --key "$keys/root.pem"
python3 avbtool.py verify_image --image "$img" --key "$keys/root.pem"
sha256sum "$img" "$src" result.apk
