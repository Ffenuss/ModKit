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
sudo apt-get update -qq
sudo apt-get install -y hidl-gen=10.0.0+r36-3.1
dpkg-query -W hidl-gen
echo '56ac53b00f2418b3ceab7547eec395e80a7a4ca77ed22924207dd74c1bd44924  /usr/bin/hidl-gen' | sha256sum -c -
for pkg in android.hidl.base@1.0 android.hidl.manager@1.0 android.hardware.graphics.common@1.{0,1,2} android.hardware.graphics.mapper@4.0; do
  hidl-gen -Lc++-headers -ohdr -randroid.hardware:hardware/interfaces -randroid.hidl:transport "$pkg"
done
sha256sum hdr/android/hardware/graphics/mapper/4.0/IMapper.h
grep '^#include' cros_gralloc/*.h cros_gralloc/aidl/Allocator.cpp
cp Allocator.h cros_gralloc/aidl/
python3 headers.py "$cxx"
status=0
for src in Main.cpp cros_gralloc/aidl/Allocator.cpp; do
  "$cxx" -std=c++17 -fPIC -I. -Iplatform -Ihdr -MD -c "$src" || status=$?
done
if [[ $status == 0 ]]; then
  file Main.o Allocator.o
  sha256sum Main.o Allocator.o
  readelf -h Main.o Allocator.o | grep -E 'Machine:|Type:'
  nm -uC Main.o Allocator.o >imports.txt
  grep -E 'cros_gralloc|Gralloc4|android::base|native_handle|android::hardware' imports.txt | head -25 || true
  cp Main.d main-deps.txt
  cp Allocator.d allocator-deps.txt
  "$cxx" Main.o Allocator.o allocator-v2.so -lbinder_ndk -llog -Wl,-z,defs -o allocator-service
  readelf -h -d allocator-service
fi
exit "$status"
