#!/bin/bash
# Run after bash aidl15.sh in a fresh workspace.
set -euo pipefail
python3 - <<'PY'
from discover import read
from pathlib import Path
import hashlib,base64
for name in ("Main.cpp","Allocator.h"):
    path="cros_gralloc/aidl/"+name
    [row]=[r for r in Path("sources.lock").read_text().splitlines() if r.endswith(" "+path)]
    sha,repo,rev,_=row.split()
    data=base64.b64decode(read(f"https://android.googlesource.com/{repo}/+/{rev}/{path}?format=TEXT"),validate=True)
    if hashlib.sha256(data).hexdigest()!=sha:raise ValueError(path)
    print(row)
    Path(name).write_bytes(data)
PY
grep '^#include' Main.cpp Allocator.h
cxx="$ANDROID_HOME/ndk/27.2.12479018/toolchains/llvm/prebuilt/linux-x86_64/bin/aarch64-linux-android35-clang++"
for pkg in android.hidl.base@1.0 android.hidl.manager@1.0 android.hardware.graphics.common@1.{0,1,2} android.hardware.graphics.mapper@4.0; do
  LD_LIBRARY_PATH=$PWD/hostlib ./hidl-gen -Lc++-headers -ohdr -randroid.hardware:hardware/interfaces -randroid.hidl:transport "$pkg"
done
sha256sum hdr/android/hardware/graphics/mapper/4.0/IMapper.h
grep '^#include' cros_gralloc/*.h cros_gralloc/aidl/Allocator.cpp
cp Allocator.h cros_gralloc/aidl/
python3 headers.py "$cxx"
flags=(-nostdinc++ -isystem "$PWD/site" -isystem "$ANDROID_HOME/ndk/27.2.12479018/toolchains/llvm/prebuilt/linux-x86_64/sysroot/usr/include/c++/v1")
grep ABI_ "$ANDROID_HOME/ndk/27.2.12479018/toolchains/llvm/prebuilt/linux-x86_64/sysroot/usr/include/c++/v1/__config_site" | head
status=0
for src in Main.cpp cros_gralloc/aidl/Allocator.cpp; do
  "$cxx" "${flags[@]}" -std=c++17 -fPIC -I. -Iplatform -Ihdr -MD -c "$src" || status=$?
done
if [[ $status == 0 ]]; then
  file Main.o Allocator.o
  sha256sum Main.o Allocator.o
  readelf -h Main.o Allocator.o | grep -E 'Machine:|Type:'
  nm -uC Main.o Allocator.o >imports.txt
  grep -E 'cros_gralloc|Gralloc4|android::base|native_handle|android::hardware' imports.txt | head -25 || true
  cp Main.d main-deps.txt
  cp Allocator.d allocator-deps.txt
  "$(dirname "$cxx")/ld.lld" -r Main.o Allocator.o -o combined.o
  sha256sum combined.o
  sources=(gbm/cros_gralloc/{cros_gralloc_driver,cros_gralloc_buffer,cros_gralloc_helpers,gralloc4/CrosGralloc4Utils}.cc)
  python3 driver.py "$cxx" "${sources[@]}"
  for src in "${sources[@]}"; do
    echo SOURCE "$src"
    "$cxx" "${flags[@]}" -std=c++17 -fPIC -Igbm -Igbm/cros_gralloc -Iplatform -Ihdr -MD -c "$src" || status=$?
  done
  core=()
  for unit in drv drv_array_helpers drv_helpers dumb_driver virtgpu virtgpu_cross_domain virtgpu_virgl; do
    if "${cxx%++}" -std=gnu11 -fPIC -D_GNU_SOURCE=1 -D_FILE_OFFSET_BITS=64 -Igbm -Iplatform -c "gbm/$unit.c"; then
      core+=("$unit.o")
    else status=1; fi
  done
  "$cxx" "${flags[@]}" -std=c++17 -fPIC -Iplatform -Ihdr -c NativeHandle.cpp
  sha256sum *.o
  nm -uC *.o >>imports.txt
  libs=()
  for lib in liblog libdrm libbase libbinder_ndk libcutils libgralloctypes libhidlbase libsync libaidlcommonsupport; do
    for dir in ref/vendor/lib64 ref/system/system/lib64; do
      if [[ -f $dir/$lib.so ]]; then
        sha256sum "$dir/$lib.so"
        libs+=("$dir/$lib.so")
        break
      fi
    done
  done
  "$cxx" "${flags[@]}" -std=c++17 -fPIC -Ihdr -nostdlib++ -Wl,--error-limit=0 combined.o "${core[@]}" CrosGralloc4Utils.o cros_gralloc_*.o NativeHandle.o $(find gen -name "*.cpp" | LC_ALL=C sort) "${libs[@]}" ref/system/system/lib64/libc++.so -Wl,-z,defs,--no-allow-shlib-undefined -o allocator-service
  if [[ ${ORDER_TEST:-0} == 1 ]];then
  "$cxx" "${flags[@]}" -std=c++17 -fPIC -Ihdr -nostdlib++ -Wl,--error-limit=0 combined.o "${core[@]}" CrosGralloc4Utils.o cros_gralloc_*.o NativeHandle.o $(find gen -name "*.cpp" | LC_ALL=C sort -r) "${libs[@]}" ref/system/system/lib64/libc++.so -Wl,-z,defs,--no-allow-shlib-undefined -o reversed
    sha256sum reversed
  fi
  sha256sum allocator-service
  readelf -h -d allocator-service | tee service-elf.txt
  readelf -W --dyn-syms allocator-service > service-imports.txt
  sha256sum *.o ref/system/system/lib64/libc++.so "${libs[@]}" > service-hashes.txt
  if nm allocator-service | grep backend_mock; then exit 1; fi
  source mapper15.sh
  exit "$status"
fi
exit "$status"
