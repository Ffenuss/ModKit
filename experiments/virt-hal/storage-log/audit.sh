set -eu
grep -Ei 'keymint|keymaster|genuine|keystore|manifest|sharedsecret|secureclock|key.?mint|\[ *T137\]|26.79|android.hardware.security|avc: *denied|init: .*error|linker:.*error' android.log | grep -vE 'pc 0+|\.so \(' | cut -c1-360 | tail -115
