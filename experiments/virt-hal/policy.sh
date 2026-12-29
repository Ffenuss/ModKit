set -euo pipefail
git -c http.version=HTTP/1.1 clone -q --depth 1 -b android-15.0.0_r1 https://android.googlesource.com/platform/system/sepolicy se
test "$(git -C se rev-parse HEAD)" = ad1c4255c49d57fe885894a8b690c0dfd542100b
git -C se grep -n 'starting_at_board_api' -- ':!prebuilts' | grep -v '\.te:' | head -18 || true
ls se/flagging
cat se/flagging/*.m4 | head -75 || true
git -C se grep -n 'se_flags\|flagging/' -- Android.bp | head -20 || true
