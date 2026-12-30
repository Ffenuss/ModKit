set -euo pipefail
sudo apt-get update -qq
sudo apt-get install -y erofs-utils fdisk bison flex
echo '4f2a2fc64fae7886ed94be53bff4b7643a708e8c236f8b284b603c5b6271e70a  images/vendor.img' | sha256sum -c -
fsck.erofs --extract="$PWD/old" images/vendor.img
readelf -Ws old/bin/hw/*allocator* | grep -Ei 'Stability|markVintf|markSystem|markVendor' || true
bash composer.sh >composer.log 2>&1 || { tail -24 composer.log; exit 1; }
grep -nE 'BINDER_STABILITY|markVintf|markVendor|markSystem' $(find . -name IAllocator.cpp | head -1)
grep -nE 'getInterfaceVersion|Failed to query' native/libs/ui/Gralloc5.cpp || true
mkdir A
cp *.sh *.py *.lock A/
for d in gbm hal-src site hidl-gen hostlib unique_fd.h NativeHandle.cpp ref;do ln -s "$PWD/$d" "A/$d"; done
cd A
bash aidl15.sh >aidl.log 2>&1 || { tail -20 aidl.log; exit 1; }
grep -nE 'BINDER_STABILITY|markVintf|markVendor|markSystem' $(find gen -name IAllocator.cpp)
sed -i 's/^flags=(/flags=(-DBINDER_STABILITY_SUPPORT -D__ANDROID_VNDK__ /' allocator15.sh
bash allocator15.sh >allocator.log 2>&1 || { tail -25 allocator.log; exit 1; }
readelf --dyn-syms -W allocator-service | grep AIBinder_markVintfStability
sha256sum allocator-service
