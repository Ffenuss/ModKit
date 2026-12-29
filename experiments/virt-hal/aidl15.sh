set -euo pipefail
ndk="$ANDROID_HOME/ndk/27.2.12479018"
aidl="$ANDROID_HOME/build-tools/35.0.0/aidl"
"$ANDROID_HOME/cmdline-tools/latest/bin/sdkmanager" "build-tools;35.0.0" "ndk;27.2.12479018" >/dev/null
sha256sum "$aidl"
"$aidl" --help 2>&1 | head -14 || true
python3 -u aidl15.py
mkdir gen hdr
for file in $(find api -name '*.aidl' | sort); do
  "$aidl" --lang=ndk --structured --min_sdk_version=35 -Iapi -ogen -hhdr "$file"
done
find hdr -name '*.h' -exec sha256sum {} +
cxx="$ndk/toolchains/llvm/prebuilt/linux-x86_64/bin/aarch64-linux-android35-clang++"
"$cxx" -std=c++17 -Ihdr -fPIC -c gen/android/hardware/graphics/allocator/{AllocationResult,BufferDescriptorInfo}.cpp
file *.o
sha256sum *.o
