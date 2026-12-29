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
make -C sx/libselinux/src -j4 LABEL_BACKEND_ANDROID=y LABEL_BACKEND_ANDROIDT=y USE_PCRE2=y libselinux.a >labels.log
cc -Isx/libsepol/include -Isx/libselinux/include se/tools/checkfc.c sx/libselinux/src/libselinux.a sx/libsepol/src/libsepol.a -lpcre2-8 -o checkfc
sed -n '448,468p' se/tools/checkfc.c
./checkfc linked.bin bsp/sepolicy/file_contexts
./checkfc -s linked.bin "$plat/plat_service_contexts"
./checkfc -l linked.bin "$plat/plat_hwservice_contexts"
