set -euo pipefail
plat=ref/system/system/etc/selinux
ls "$plat/mapping"
extra=()
for p in ref/{system_ext,product}/etc/selinux;do
 for file in "$p"/*_sepolicy.cil "$p/mapping/202404.cil";do [[ ! -f $file ]] || extra+=("$file");done
done
sha256sum "$plat/plat_sepolicy.cil" "$plat/mapping/202404.cil" "${extra[@]}" public.versioned vendor.cil
sed -n '778,785p' vendor.cil | cut -c1-240
grep -c neverallow "$plat/plat_sepolicy.cil"
ota/bin/secilc -m -M true -G -c 30 -o linked.bin -f linked.fc "$plat/plat_sepolicy.cil" "$plat/mapping/202404.cil" "${extra[@]}" public.versioned vendor.cil
sha256sum linked.bin
sed -n '113,145p' sx/libselinux/src/Makefile
cc -DBUILD_HOST -DNO_MEDIA_BACKEND -DNO_DB_BACKEND -DNO_X_BACKEND -DUSE_PCRE2 -DPCRE2_CODE_UNIT_WIDTH=8 -D_GNU_SOURCE -Isx/libsepol/include -Isx/libselinux/include -Isx/libselinux/src se/tools/checkfc.c sx/libselinux/src/{callbacks,freecon,label,label_file,label_backends_android,regex,label_support,matchpathcon,setrans_client,sha1,booleans}.c sx/libsepol/src/libsepol.a -lpcre2-8 -o checkfc
sed -n '448,468p' se/tools/checkfc.c
./checkfc linked.bin bsp/sepolicy/file_contexts
./checkfc -s linked.bin "$plat/plat_service_contexts"
./checkfc -l linked.bin "$plat/plat_hwservice_contexts"
