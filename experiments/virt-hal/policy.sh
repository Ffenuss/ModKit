set -euo pipefail
git -c http.version=HTTP/1.1 clone -q --depth 1 -b android-15.0.0_r1 https://android.googlesource.com/platform/system/sepolicy se
test "$(git -C se rev-parse HEAD)" = ad1c4255c49d57fe885894a8b690c0dfd542100b
cat se/vendor/hal_graphics_{allocator,composer}_default.te
ls se/vendor
ls se/public | grep -v '.te$' || true
grep -n -A40 'policyConfOrder' se/build/soong/policy.go || true
sudo apt-get update -qq
sudo apt-get install -y erofs-utils checkpolicy secilc
ls se/private | grep -vE '\.te
bash reference.sh
ls ota/bin | grep -E 'secilc|policy|seapp|vintf|linker|context|cil'
ls ref/system/system/etc/selinux
ls ref/vendor/etc/selinux
cat ref/vendor/etc/selinux/plat_sepolicy_vers.txt
grep -E 'graphics.(composer3|allocator)' ref/system/system/etc/selinux/plat_service_contexts

ls se/build/soong
bash archives.sh
bash reference.sh
ls ota/bin | grep -E 'secilc|policy|seapp|vintf|linker|context|cil'
ls ref/system/system/etc/selinux
ls ref/vendor/etc/selinux
cat ref/vendor/etc/selinux/plat_sepolicy_vers.txt
grep -E 'graphics.(composer3|allocator)' ref/system/system/etc/selinux/plat_service_contexts
