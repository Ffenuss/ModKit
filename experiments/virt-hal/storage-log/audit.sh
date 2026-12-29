set -eu
grep -Ei 'keymint|keymaster|genuine|keystore2|sharedsecret|secureclock|key.?mint|27.06|android.hardware.security|avc: *denied|init: .*error|linker:.*error|late-fs|binder.*error|denied|HAL service' android.log | grep -vE 'pc 0+|\.so \(|Waited one second|as a lazy|interface_start|does not exist|trying to start' | cut -c1-260 | head -90 || true
grep -E '(^\[ +1[789]\.|^\[ +20\.)' android.log | cut -c1-195 | head -65
