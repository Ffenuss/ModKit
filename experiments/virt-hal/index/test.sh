set -euo pipefail
cd "$(dirname "$0")"
pkg=dev.modkit.indexprobe
adb install base.apk
phase() {
  adb shell am force-stop "$pkg"
  adb shell am instrument -w -e phase "$1" "$pkg/.Probe" | tee "$1.log"
  grep -F "proof=$2" "$1.log"
}
phase seed SEEDED_3
adb exec-out run-as "$pkg" cat files/guest.raw > old.raw
test "$(stat -c%s old.raw)" = 1048576
phase advance COMMITTED_9
adb exec-out run-as "$pkg" cat files/guest.raw > new.raw
sha256sum old.raw new.raw
if cmp -s old.raw new.raw; then exit 1; fi
adb shell am force-stop "$pkg"
adb shell -T "run-as $pkg sh -c 'cat > files/guest.raw'" < old.raw
adb exec-out run-as "$pkg" cat files/guest.raw | cmp old.raw -
phase restore DISK_3_HOST_9_REJECT_DECREASE_REPLAY_TAMPER_TRUNCATE
