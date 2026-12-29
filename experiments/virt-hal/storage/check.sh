set -euo pipefail
cd "$(dirname "$0")/../fulldisk"
bash test.sh
grep -Ei 'keymint|keystore2.*(signal|exited)|mount_all|fs_mgr|bpfload|netbpfload|/data/apex|user0|failed to mount|tethering|CANNOT LINK|keystore2/src|sharedsecret|binder transaction error|apexd.status|secureclock|keystore2: |vendor.keymint|reboot:|ro.crypto|avc: *denied' android.log | cut -c1-250 | head -120 || true
grep -Ei 'metadata_encryption|keymaster|keymint|vold:|keystore2:|/data/.*(failed|failure)|crypto|avc: *denied|/dev/block/vda11|bpfloader' android.log | sed -n '1,85p' | cut -c1-295 || true
grep -iE 'mount_all|by-name/userdata|vda11|encryptFstab|cryptfs|keymint|gatekeeper|keymaster|decompress|com.android.tethering|bpfload|apexd.status|avc: denied|SystemServer|zygote|powerctl|reboot:|metadata encryption|fscrypt|device-mapper: default-key' android.log | cut -c1-290 | tail -150 || true
if grep -q 'netbpfload-missing' android.log; then echo 'Still on system fallback'; exit 1; fi
grep -Ei 'service .bpfloader.*(status 0|success)|netbpfload: .*success|starting service .zygote' android.log

grep -Ei 'drm|virtio_gpu|graphics.allocator|composer3|zygote|SystemServer|system_server|SurfaceFlinger|CANNOT LINK|linker:|avc: *denied|out of memory|killed process|EGL' android.log | cut -c1-285 | sed -n '1,100p'
grep -F 'NetBpfLoad: success.' android.log
grep -E 'cryptfs init_user0.*exited with status 0' android.log
grep -E 'Initialized virtio_gpu|virtio_gpu.*scanouts' android.log
grep -F "started service 'zygote' has pid" android.log
