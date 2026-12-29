set -euo pipefail
export GIT_CONFIG_COUNT=1 GIT_CONFIG_KEY_0=http.version GIT_CONFIG_VALUE_0=HTTP/1.1
tag=android-15.0.0_r1
base=https://android.googlesource.com/platform
git init -q drm
git -C drm fetch -q --depth 1 "$base/external/drm_hwcomposer" 6e158615ef02ea7b3da95ef8028ef3369125efca
git -C drm checkout -q FETCH_HEAD
git clone -q --depth 1 --filter=blob:none --sparse -b "$tag" "$base/hardware/interfaces" hal-src
git -C hal-src sparse-checkout set graphics common
test "$(git -C hal-src rev-parse HEAD)" = 488942f82bd1bc9ad1cb65a02c71421dc3a6a3d6
cat drm/Android.bp
find hal-src/graphics -name .hash | grep /3/
grep -rh '^#include <' drm/{hwc3,drm,backend,compositor,utils,bufferinfo} | sort -u
