set -euo pipefail
cd "$(dirname "$0")"
pkg=dev.modkit.indexprobe
adb install base.apk
adb shell am instrument -w "$pkg/.Probe" > result.txt &
pid=$!
while kill -0 "$pid" 2>/dev/null; do
    adb shell ps -A -o PID,RSS,NAME | grep libvirtprobe >> rss.txt || true
    sleep 0.5
done
wait "$pid" || true
cat result.txt
awk '$2>peak {peak=$2} END{print "sampled QEMU peak RSS KiB",peak}' rss.txt
adb exec-out run-as "$pkg" cat cache/error || true
adb exec-out run-as "$pkg" cat cache/guest.log > android.log
grep -E 'GATE|LIBAVB|V4 |CHANNEL|Starting kernel|Linux version|EL1|EL2|/init|init:|panic|SELinux' android.log | tail -65 || true
grep -F 'proof=FIRST_STAGE floor=3' result.txt
