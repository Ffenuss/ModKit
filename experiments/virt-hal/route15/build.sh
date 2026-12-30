set -euo pipefail
base=https://android.googlesource.com/platform
for url in system/media/+/0287f16fc74c607c04a9570ee3ae914e1285cd2c/alsa_utils/Android.bp hardware/interfaces/+/488942f82bd1bc9ad1cb65a02c71421dc3a6a3d6/audio/aidl/default/Android.bp; do
 curl -fsSL --retry 2 "$base/$url?format=TEXT" | base64 -d | grep -Ei 'srcs|\.c"|\.cpp"|libtiny|libaudio|libbase'
done
curl -fsSL "$base/hardware/interfaces/+/488942f82bd1bc9ad1cb65a02c71421dc3a6a3d6/audio/aidl/default/?format=JSON" | grep 'name'
