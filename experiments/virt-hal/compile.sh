set -euo pipefail
export LC_ALL=C
flags=(--fatal-warnings -s -Dmls_num_sens=1 -Dmls_num_cats=1024 -Dtarget_arch=arm64 -Dtarget_build_variant=userdebug -Dtarget_board_api_level=202504)
for key in full_treble compatible_property treble_sysprop_neverallow enforce_sysprop_owner enforce_debugfs_restriction with_dexpreopt;do flags+=("-Dtarget_$key=true");done
for key in with_asan with_native_coverage exclude_build_test recovery requires_insecure_execmem_for_swiftshader;do flags+=("-Dtarget_$key=false");done
shopt -s nullglob
files=(se/flagging/te_macros)
for name in security_classes initial_sids access_vectors global_macros neverallow_macros mls_macros mls_decl mls policy_capabilities te_macros ioctl_defines ioctl_macros attributes '*.te' roles_decl roles users initial_sid_contexts fs_use genfs_contexts port_contexts;do
 for d in public private vendor;do
   for src in se/$d/$name;do
     if [[ -f $src ]];then files+=("$src");fi
   done
 done
done
m4 "${flags[@]}" "${files[@]}" >full.conf
grep -c '^neverallow' full.conf
checkpolicy -M -c 30 -C -o full.cil full.conf
secilc -m -M true -G -c 30 -o full.bin -f full.fc full.cil se/private/technical_debt.cil
sha256sum full.bin

for mode in mask public combined; do
 dirs=(prebuilts/api/202404/public reqd_mask)
 [[ $mode != mask ]] || dirs=(reqd_mask)
 [[ $mode != combined ]] || dirs+=(vendor)
 flags+=( -Dtarget_board_api_level=202404 )
files=(se/flagging/te_macros)
for name in security_classes initial_sids access_vectors global_macros neverallow_macros mls_macros mls_decl mls policy_capabilities te_macros ioctl_defines ioctl_macros attributes '*.te' roles_decl roles users initial_sid_contexts fs_use genfs_contexts port_contexts;do
 for d in "${dirs[@]}";do
   for src in se/$d/$name;do
     if [[ -f $src ]];then files+=("$src");fi
   done
 done
done
m4 "${flags[@]}" "${files[@]}" >"$mode.conf"
checkpolicy -M -c 30 -C -o "$mode.cil" "$mode.conf"
done
grep 'hal_graphics_composer_default' combined.cil | head -25 || true
