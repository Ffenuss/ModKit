#!/bin/bash
set -euo pipefail
python3 stage.py
sha256sum ref/system/system/etc/vintf/compatibility_matrix.202404.xml
find ota/bin -iname '*apex*'
grep target-level ref/vendor/etc/vintf/manifest.xml
grep -hE '^ro.(product.first_api_level|vendor.build.fingerprint)=' ref/vendor/build.prop || true
mkdir -p tree/apex
for p in system product system_ext vendor odm; do
  path=ref/$p
  if [[ $p == system ]]; then path=ref/system/system; fi
  if [[ $p == odm ]]; then path=ref/vendor/odm; fi
  ln -s "$PWD/$path" tree/$p
done
ota/bin/apexd_host --help 2>&1 | head -30 || true
status=0
PATH="$PWD/ota/bin:$PATH" ota/bin/apexd_host --tool_path "$PWD/ota" --apex_path "$PWD/tree/apex" \
  --system_path "$PWD/tree/system" --product_path "$PWD/tree/product" --system_ext_path "$PWD/tree/system_ext" \
  --vendor_path "$PWD/tree/vendor" --odm_path "$PWD/tree/odm" >apex.txt 2>&1 || status=$?
echo APEX_STATUS "$status"
tail -8 apex.txt
for mode in system vendor compat; do
  args=(--check-one --dirmap "/$mode:$PWD/ref/$mode")
  if [[ $mode == system ]]; then args=(--check-one --dirmap "/system:$PWD/ref/system/system"); fi
  if [[ $mode == compat ]]; then
    api=$(sed -n "s/^ro.product.first_api_level=//p" ref/vendor/build.prop)
    args=(--check-compat --property "ro.product.first_api_level=$api" --dirmap "/system:$PWD/ref/system/system" --dirmap "/odm:$PWD/ref/vendor/odm")
    for p in vendor product system_ext system_dlkm; do args+=(--dirmap "/$p:$PWD/ref/$p"); done
  fi
  if [[ $mode == compat && -f tree/apex/apex-info-list.xml ]]; then
    args+=(--dirmap "/apex:$PWD/tree/apex")
    sha256sum tree/apex/apex-info-list.xml
  fi
  status=0
  ota/bin/checkvintf "${args[@]}" >"$mode.txt" 2>&1 || status=$?
  echo VINTF_STATUS "$mode" "$status"
  grep -Ei 'apex-info|error:|incompatible' "$mode.txt" | cut -c1-200 | tail -5 || true
  tail -3 "$mode.txt"
done
ndk="$ANDROID_HOME/ndk/27.2.12479018"
if [[ ! -d "$ndk" ]]; then "$ANDROID_HOME/cmdline-tools/latest/bin/sdkmanager" "ndk;27.2.12479018" >/dev/null; fi
bin=$ndk/toolchains/llvm/prebuilt/linux-x86_64/bin
src=source/platform
drm=$src/external/drm_hwcomposer
gbm=$src/external/minigbm/cros_gralloc
head -6 "$drm/NOTICE" "$gbm/../LICENSE"
cxx=("$bin/aarch64-linux-android35-clang++" -std=c++17 -fPIC -I"$src/hardware/interfaces/graphics/mapper/stable-c/include" -I"$src/system/core/libcutils/include" -I"$drm" -I"$gbm")
for file in "$drm/hwc3/service.cpp" "$gbm/aidl/Main.cpp" "$gbm/mapper_stablec/Mapper.cpp"; do
  log=$(basename "$file").txt
  status=0
  "${cxx[@]}" -c "$file" >"$log" 2>&1 || status=$?
  echo SOURCE "$file" "$status"
  head -6 "$log"
done
libs=(ref/vendor/lib64/android.hardware.graphics.{composer3-V3,allocator-V2}-ndk.so)
sha256sum "${libs[@]}"
echo '#include <android/hardware/graphics/mapper/IMapper.h>
static_assert(sizeof(void*)==8 && sizeof(AIMapper)>0);' > probe.cpp
i=0
for lib in "${libs[@]}"; do
  sym=$("$bin/llvm-nm" -D --defined-only "$lib" | awk '/I(Composer|Allocator)10descriptorE/{sub(/@.*/,"",$3); print $3;exit}')
  [[ $sym =~ ^_Z[A-Za-z0-9_]+$ ]]
  echo "$sym"
  echo "extern \"C\" const unsigned char obj$i[] __asm__(\"$sym\");
extern \"C\" const void* address$i(){return obj$i;}" >>probe.cpp
  i=$((i+1))
done
"${cxx[@]}" -shared -nostdlib++ -Wl,-z,defs probe.cpp "${libs[@]}" -o abi.so
"$bin/llvm-readelf" -h -d abi.so | grep -E 'Machine:|NEEDED'
sha256sum abi.so
