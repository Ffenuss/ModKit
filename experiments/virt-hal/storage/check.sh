set -euo pipefail
cd "$(dirname "$0")/../fulldisk"
bash test.sh
grep -Ei 'metadata_encryption|keymaster|keymint|vold:|keystore2:|/data/.*(failed|failure)|crypto|avc: *denied|/dev/block/vda11|bpfloader' android.log | sed -n '1,85p' | cut -c1-295 || true
grep -iE 'mount_all|by-name/userdata|vda11|encryptFstab|cryptfs|keymint|gatekeeper|keymaster|decompress|com.android.tethering|bpfload|apexd.status|avc: denied|SystemServer|zygote|powerctl|reboot:|metadata encryption|fscrypt|device-mapper: default-key' android.log | cut -c1-290 | tail -150 || true
if grep -q 'netbpfload-missing' android.log; then echo 'Still on system fallback'; exit 1; fi
grep -Ei 'service .bpfloader.*(status 0|success)|netbpfload: .*success|starting service .zygote' android.log
