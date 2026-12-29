set -euo pipefail
mkdir -p report/public
exec > >(tee report/trust.txt) 2>&1
src=kernel_common-3883774301afca050e47c8c864fcdc74ee0116ea
for n in A B;do
  root=../virt-ack/$n/$src
  sha256sum "$root/arch/arm64/boot/Image" "$root/certs/signing_key.x509" "$n/allocator-service" "$n/mapper.minigbm.so"
  echo "7e9c26f6b493ce274ccd0444b86eb4efa9d114cd8a0b7bc1166638060f216c3f  $root/.config" | sha256sum -c -
  if [[ $n == A ]];then
    cp "$root/arch/arm64/boot/Image" Image.v1
    cp "$root/.config" virt-v1.config
    openssl x509 -inform DER -in "$root/certs/signing_key.x509" -out report/public/module-cert.pem
  fi
  cmp Image.v1 "$root/arch/arm64/boot/Image"
  cmp A/allocator-service "$n/allocator-service"
  cmp A/mapper.minigbm.so "$n/mapper.minigbm.so"
done
git rev-parse HEAD
sha256sum *.lock joint-v1.json *.sh *.py bsp/fstab.virt >report/provenance.txt
ln -s A pair
python3 vendor-v1.py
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
checkvintf --check-compat --kernel "6.6.30:$PWD/virt-v1.config" "${args[@]}" --dirmap "/system:$PWD/ref/system/system" --property ro.product.first_api_level=35 >report/compat.txt 2>&1 || full=$?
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
mkbootimg --header_version 4 --kernel Image.v1 --output images/boot.img
unpack_bootimg --boot_img images/boot.img --out unpacked-boot
cmp unpacked-boot/kernel Image.v1
cat ref/system/system/etc/selinux/plat_file_contexts target/vendor/etc/selinux/vendor_file_contexts > virt.fc
./checkfc linked.bin virt.fc
mkfs.erofs -T 1725148800 -U 053443b8-622b-440b-83cd-cc320ffe3505 --mount-point=/vendor --file-contexts=virt.fc --force-uid=0 --force-gid=0 images/vendor.img target/vendor
/usr/bin/fsck.erofs images/vendor.img
sha256sum images/*.img | tee report/unsigned.txt
umask 077
keys=$(mktemp -d)
openssl genpkey -algorithm RSA -pkeyopt rsa_keygen_bits:4096 -out "$keys/test.pem" 2>/dev/null
openssl pkey -in "$keys/test.pem" -pubout -out "$keys/pub.pem"
cp "$keys/pub.pem" report/public/avb.pem
avbtool extract_public_key --key "$keys/test.pem" --output report/public/avb.avbpubkey
sign=(--algorithm SHA256_RSA4096 --key "$keys/test.pem")
for name in boot init_boot vendor_boot;do
 avbtool add_hash_footer --partition_name "$name" --partition_size 67108864 --image "images/$name.img" "${sign[@]}"
done
avbtool add_hashtree_footer --hash_algorithm sha256 --partition_name vendor --partition_size 67108864 --image images/vendor.img "${sign[@]}"
args=()
for name in boot init_boot vendor_boot vendor system system_ext product system_dlkm;do
 if [[ -f partitions/$name.img && $name != vendor ]];then
   ln -s "$PWD/partitions/$name.img" "images/$name.img"
 else
   avbtool verify_image --image "images/$name.img" --key "$keys/pub.pem"
 fi
 args+=(--include_descriptors_from_image "images/$name.img")
done
avbtool make_vbmeta_image "${args[@]}" "${sign[@]}" --padding_size 4096 --output images/vbmeta.img
avbtool verify_image --image images/vbmeta.img --key "$keys/pub.pem" | tee report/verified.txt
avbtool info_image --image images/vbmeta.img >report/vbmeta.txt
sha256sum images/*.img "$keys/pub.pem" | tee report/signed.txt
sha256sum report/public/*
mkdir mutation
for name in images/*.img;do ln -s "$PWD/$name" "mutation/${name##*/}";done
# Replace only the test symlink atomically with a private modified copy.
python3 - <<'PY'
from pathlib import Path
import shutil
p=Path("mutation/test.copy")
shutil.copyfile("images/boot.img",p)
with p.open("r+b") as f:
    f.seek(4096)
    b=f.read(1)
    f.seek(4096)
    f.write(bytes([b[0]^1]))
p.replace("mutation/boot.img")
PY
if avbtool verify_image --image mutation/vbmeta.img --key report/public/avb.pem >report/negative.txt 2>&1; then exit 1;fi
cat report/negative.txt
grep -Ei 'digest|hash.*(mismatch|not match)|boot.*(mismatch|not match)' report/negative.txt
avbtool verify_image --image images/vbmeta.img --key report/public/avb.pem
python3 layout.py
echo OFFLINE_V1_OK
