set -euo pipefail
mkdir report pair
cp *.sh *.py *.lock pair/
for d in gbm hal-src site hidl-gen hostlib unique_fd.h NativeHandle.cpp ref; do ln -s "$PWD/$d" "pair/$d"; done
(
 cd pair
 bash aidl15.sh
 bash allocator15.sh
)
python3 vendor.py
grep 'unresolved' report/needed.txt | head -10 || true
mkdir -p target/{odm,apex}
export PATH="$PWD/ota/bin:$PATH"
apexd_host --tool_path "$PWD/ota" --apex_path "$PWD/target/apex" --system_path "$PWD/ref/system/system" --product_path "$PWD/ref/product" --system_ext_path "$PWD/ref/system_ext" --vendor_path "$PWD/target/vendor" --odm_path "$PWD/target/odm" >report/apex.txt 2>&1
test -s target/apex/apex-info-list.xml
args=(--dirmap "/vendor:$PWD/target/vendor")
one=0
checkvintf --check-one "${args[@]}" >report/vendor-only.txt 2>&1 || one=$?
for p in apex odm; do args+=(--dirmap "/$p:$PWD/target/$p"); done
for p in product system_ext system_dlkm; do args+=(--dirmap "/$p:$PWD/ref/$p"); done
full=0
checkvintf --check-compat "${args[@]}" --dirmap "/system:$PWD/ref/system/system" --property ro.product.first_api_level=35 >report/compat.txt 2>&1 || full=$?
echo "VENDOR_CHECK=$one SYSTEM_VENDOR=$full" | tee report/status.txt
tail -12 report/vendor-only.txt
tail -16 report/compat.txt
find ref/system/system ref/product ref/system_ext -name 'lib*EGL*.so' -o -name 'lib*GLES*.so' -o -name '*swiftshader*' | tee report/egl.txt
find target/vendor -type f -printf '%m %s %p\n' | sort >report/tree.txt
du -sh target/vendor
test "$one" = 0 && test "$full" = 0
test -f target/vendor/etc/selinux/vendor_sepolicy.cil
