set -euo pipefail
grep -E '^\[ +([12][0-9]|3[0-4])\.' android.log | grep -viE 'ethernet|lazy|one second|interface_start| pc 00|scanning|loop|activated|apexd-bootstrap|mounted|Starting parsing|[Pp]arsing|e2fsck|class_start' | head -165 | cut -c1-198 || true
