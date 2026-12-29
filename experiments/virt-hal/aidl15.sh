set -euo pipefail
ndk="$ANDROID_HOME/ndk/27.2.12479018"
aidl="$ANDROID_HOME/build-tools/35.0.0/aidl"
"$ANDROID_HOME/cmdline-tools/latest/bin/sdkmanager" "build-tools;35.0.0" "ndk;27.2.12479018" >/dev/null
if [[ ${1:-all} != platform ]]; then
echo "9f66f710d044e7b8539441d75a34a873445f6e803c6377f15dda1377495172e6  $aidl" | sha256sum -c -
"$aidl" --help 2>&1 | head -14 || true
python3 -u aidl15.py | tee fetched.lock
diff -u aidl15.lock fetched.lock
cat v2.hash
grep '^import' hardware/interfaces/graphics/mapper/4.0/*.hal
apt-cache search hidl-gen
mkdir gen hdr
for file in $(find api -name '*.aidl' | sort); do
  opts=()
  if [[ $file == */IAllocator.aidl ]]; then opts=(--version=2 --hash="$(tail -1 v2.hash)"); fi
  "$aidl" "${opts[@]}" --lang=ndk --structured --stability=vintf --min_sdk_version=35 -Iapi --out=gen --header_out=hdr "$file"
done
find hdr -name '*.h' -exec sha256sum {} +
cxx="$ndk/toolchains/llvm/prebuilt/linux-x86_64/bin/aarch64-linux-android35-clang++"
"$cxx" -std=c++17 -Ihdr -fPIC -c gen/android/hardware/graphics/allocator/{AllocationResult,BufferDescriptorInfo}.cpp
file *.o
sha256sum *.o
"$cxx" -std=c++17 -Ihdr -fPIC -shared -Wl,-z,defs *.o gen/android/hardware/common/NativeHandle.cpp gen/android/hardware/graphics/common/ExtendableType.cpp -lbinder_ndk -o liballocator_parcels.so
readelf -h -d liballocator_parcels.so | grep -E 'Machine:|NEEDED'
sha256sum liballocator_parcels.so
"$cxx" -std=c++17 -Ihdr -fPIC -shared -Wl,-z,defs $(find gen -name '*.cpp' | LC_ALL=C sort) -lbinder_ndk -o allocator-v2.so
sha256sum allocator-v2.so
readelf -h -d allocator-v2.so | grep -E 'Machine:|NEEDED'
fi
cxx="$ndk/toolchains/llvm/prebuilt/linux-x86_64/bin/aarch64-linux-android35-clang++"
if [[ ${1:-all} == parcels ]]; then exit 0; fi
echo 'Standalone platform header diagnostic (separate from the parcel library)'
status=0
printf '#include <android/binder_manager.h>\n' | "$cxx" -std=c++17 -Iplatform -x c++ -fsyntax-only - || status=$?
echo "PLATFORM_HEADER_STATUS=$status"
exit "$status"
