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
install -m644 bsp/fstab.virt target/vendor/etc/fstab.virt
bash policy.sh
grep 'unresolved' report/needed.txt | head -10 || true
mkdir -p target/{odm,apex}
export PATH="$PWD/ota/bin:$PATH"
apexd_host --tool_path "$PWD/ota" --apex_path "$PWD/target/apex" --system_path "$PWD/ref/system/system" --product_path "$PWD/ref/product" --system_ext_path "$PWD/ref/system_ext" --vendor_path "$PWD/target/vendor" --odm_path "$PWD/target/odm" >report/apex.txt 2>&1
test -s target/apex/apex-info-list.xml
bash namespaces.sh
args=(--dirmap "/vendor:$PWD/target/vendor")
one=0
checkvintf --check-one "${args[@]}" >report/vendor-only.txt 2>&1 || one=$?
for p in apex odm; do args+=(--dirmap "/$p:$PWD/target/$p"); done
for p in product system_ext system_dlkm; do args+=(--dirmap "/$p:$PWD/ref/$p"); done
full=0
checkvintf --check-compat --kernel "6.6.30:$PWD/../virt-ack/virt.config" "${args[@]}" --dirmap "/system:$PWD/ref/system/system" --property ro.product.first_api_level=35 >report/compat.txt 2>&1 || full=$?
echo "VENDOR_CHECK=$one SYSTEM_VENDOR=$full" | tee report/status.txt
tail -12 report/vendor-only.txt
tail -16 report/compat.txt
find ref/system/system ref/product ref/system_ext -name 'lib*EGL*.so' -o -name 'lib*GLES*.so' -o -name '*swiftshader*' | tee report/egl.txt
find target/vendor -type f -printf '%m %s %p\n' | sort >report/tree.txt
du -sh target/vendor
grep -A12 '<system-sdk' ref/system/system/etc/vintf/manifest.xml || true
grep -iE 'error|incompatible' report/compat.txt | tail -8 || true
awk '$3=="unresolved/APEX"{print $2}' report/needed.txt | sort -u | while read -r so;do
 echo "APEX_CANDIDATE $so $(find target/apex -name "$so" | head -2)"
done | tee report/apex-deps.txt
(cd target/vendor && find . -type f -print0 | sort -z | xargs -0 sha256sum) > report/installed.txt
git -C hal-src rev-parse HEAD
for item in system/sepolicy:ad1c4255c49d57fe885894a8b690c0dfd542100b external/swiftshader:86756f910f829bd2347dae22b33fda5158db464a;do
  repo=${item%:*}
  dst=${repo##*/}
  git -c http.version=HTTP/1.1 clone --depth 1 --no-checkout --filter=blob:none -q -b android-15.0.0_r1 https://android.googlesource.com/platform/$repo "$dst"
  test "$(git -C "$dst" rev-parse HEAD)" = "${item#*:}"
done
git -C swiftshader show HEAD:src/Android.bp | grep -E 'name:|stem:|vendor:' | head -50 | tee report/software.txt
git -C sepolicy show HEAD:vendor/file_contexts | grep -E 'hal_graphics_(composer|allocator)_default_exec' | tee report/labels.txt
test "$one" = 0
test "$full" = 0
bash boot-parts.sh
if [[ ${PARTS_ONLY:-false} == true ]];then
  bash verify-parts.sh
  echo 'OFFLINE component test only. No boot.img, vbmeta or installed disk.'
  exit 0
fi
bash avb-virt.sh
for gate in etc/selinux/vendor_sepolicy.cil etc/selinux/vendor_file_contexts etc/fstab.virt lib64/egl;do
  if [[ ! -e target/vendor/$gate ]]; then echo "BLOCKED $gate";fi
done | tee report/blockers.txt
echo "BLOCKED runtime linker namespace and vendor VNDK access unverified" | tee -a report/blockers.txt
test "$one" = 0
test "$full" = 0
test ! -s report/blockers.txt
