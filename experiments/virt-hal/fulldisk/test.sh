set -euo pipefail
cd "$(dirname "$0")"
pkg=dev.modkit.indexprobe
adb install base.apk
adb shell df -h /data
adb shell run-as "$pkg" mkdir -p cache
gzip -1 -c assets/good.raw | adb shell -T "run-as $pkg sh -c 'gzip -dc > cache/good.raw'"
test "$(sha256sum assets/good.raw | cut -d' ' -f1)" = "$(adb shell run-as "$pkg" sha256sum cache/good.raw | cut -d' ' -f1)"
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
grep -E 'GATE|LIBAVB|V4 |CHANNEL|Starting kernel|Linux version|EL1|EL2|/init|init:|panic|SELinux' android.log | tail -150 || true
grep -F 'proof=FIRST_STAGE floor=3' result.txt
if grep -Fq 'init second stage started' android.log; then echo SECOND_STAGE_OBSERVED; else echo SECOND_STAGE_UNCONFIRMED; fi
grep -E 'device-mapper: verity|mounted filesystem|erofs: .*mounted|[Zz]ygote|[Ss]ystem[Ss]erver|[Kk]ey[Mm]int|[Vv]old|[Aa][Pp][Ee][Xx]|init.*(Fatal|[Rr]eboot|[Ff]ailed)|avc: denied' android.log | tail -90 || true
tail -20 android.log
grep -F 'init second stage started!' android.log
if grep -q "insmod .*virtio_blk" android.log; then exit 1; fi
