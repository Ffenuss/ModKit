set -euo pipefail
git -c http.version=HTTP/1.1 clone -q --depth 1 -b android-15.0.0_r1 https://android.googlesource.com/platform/system/sepolicy se
test "$(git -C se rev-parse HEAD)" = ad1c4255c49d57fe885894a8b690c0dfd542100b
sudo apt-get update -qq && sudo apt-get install -y checkpolicy secilc
cat se/flagging/te_macros
git -C se grep -hE 'is_flag_enabled|is_flag_disabled' -- public private vendor | sort -u | head -15 || true
bash compile.sh
