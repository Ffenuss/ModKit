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
"$cxx" -std=c++17 -fPIC -Iplatform -Ihdr -c Main.cpp -o allocator-main.o
file allocator-main.o
sha256sum allocator-main.o
