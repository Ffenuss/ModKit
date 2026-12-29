set -euo pipefail
git -c http.version=HTTP/1.1 clone -q --depth 1 -b android-15.0.0_r1 https://android.googlesource.com/platform/system/sepolicy se
test "$(git -C se rev-parse HEAD)" = ad1c4255c49d57fe885894a8b690c0dfd542100b
sudo apt-get update -qq && sudo apt-get install -y erofs-utils checkpolicy secilc flex bison libpcre2-dev libselinux1-dev
ls se/prebuilts/api
ls se/prebuilts/api/202404 || true
ls se/reqd_mask
cat se/Android.bp | grep -C4 'vendor_sepolicy.conf' | head -42
bash compile.sh
curl -fsSL 'https://android.googlesource.com/platform/prebuilts/build-tools/+/refs/tags/android-15.0.0_r1/linux-x86/bin/?format=JSON' | grep -E 'policy|cil|checkfc|sefcontext' || true
git -C se grep -n 'version_policy' -- tools | head -18 || true
head -22 se/prebuilts/api/202404/202404_mapping.cil
head -55 se/tools/version_policy.c
git -c http.version=HTTP/1.1 clone -q --depth 1 -b android-15.0.0_r1 https://android.googlesource.com/platform/external/selinux sx
test "$(git -C sx rev-parse HEAD)" = 8d5c7f06d074449dbb3dad7fcb531ec02ff0c0d1
find sx -name android.c
grep -n 'cil_android' sx/libsepol/Android.bp || true
head -55 sx/libsepol/src/Makefile
head -32 se/tools/checkfc.c
make -C sx/libsepol/src -j4 libsepol.a >make.log
find sx -path '*/cil/android.h'
cc -Isx/libsepol/cil/include -Isx/libsepol/include -Isx/libsepol/cil/include/sepol se/tools/version_policy.c sx/libsepol/src/libsepol.a -o version_policy
./version_policy -h || true
python3 - <<'PY'
from pathlib import Path
pub=set(Path('public.cil').read_text().splitlines())
delta=[s for s in Path('combined.cil').read_text().splitlines() if s not in pub and not s.startswith(";")]
print("DELTA",len(delta))
Path("delta.cil").write_text("\n".join(delta)+"\n")
PY
./version_policy -b public.cil -t delta.cil -n 202404 -o vendor.cil
grep hal_graphics_composer_default vendor.cil | head
sed -n '778,785p' vendor.cil | cut -c1-240
bash archives.sh
bash reference.sh
bash link-policy.sh
