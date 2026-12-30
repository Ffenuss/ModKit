set -euo pipefail
base=https://android.googlesource.com/platform
for path in hardware/interfaces/+/488942f82bd1bc9ad1cb65a02c71421dc3a6a3d6/audio/aidl/default/{include/core-impl/StreamPrimary.h,include/core-impl/StreamSwitcher.h,include/core-impl/Stream.h,StreamSwitcher.cpp,primary/StreamPrimary.cpp} frameworks/av/+/1863cb0ea5a9e1340f11a435618ff863e017da29/media/audioaidlconversion/Android.bp; do
 echo "SOURCE $path"
 curl -fsSL --retry 3 "$base/$path?format=TEXT" | base64 -d > src
 case "$path" in
 *StreamPrimary.h) sed -n '24,106p' src;;
 *StreamPrimary.cpp) sed -n '37,65p;94,112p;176,254p' src;;
 *Stream.h) sed -n '503,550p' src;;
 esac
done