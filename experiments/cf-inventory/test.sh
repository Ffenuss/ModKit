#!/usr/bin/env bash
set -euo pipefail
cd experiments/cf-inventory
pkg=org.modkit.rutatest
adb install probe.apk
adb shell df /data
adb shell run-as "$pkg" mkdir -p cache
gzip -1c cf.raw | adb shell -T "run-as $pkg sh -c 'set -C; gzip -dc > cache/cf.raw'"
test "$(adb shell run-as "$pkg" sha256sum cache/cf.raw | cut -d' ' -f1)" = "$(cut -d' ' -f1 disk.sha)"
adb logcat -c
adb shell am start -W -n "$pkg/.Probe"
for i in {1..110}; do
    adb logcat -d -s CFBoot AndroidRuntime > serial.log
    if grep -Eq 'CFBoot *: (END|FAIL)' serial.log; then break; fi
    adb shell ps -A -o RSS,NAME | awk '/libvm.so/{print $1}' >> samples
    sleep 1
done
awk '$1>m{m=$1} END{print "Sampled RSS KiB",m}' samples
grep -iE 'u-boot|virtio|boot|partition|avb|error|failed|mmc|disk|pci' serial.log | grep -viE 'secret|credential|password|token|private key' | tail -110 || true
adb shell run-as "$pkg" cat cache/hvc.log | grep -Ei 'Linux version|init first stage|avb|fatal|panic|virtio_blk' | head -40 || true
sha256sum -c disk.sha
grep -q 'U-Boot [0-9]' serial.log
grep -q 'END exited=' serial.log
