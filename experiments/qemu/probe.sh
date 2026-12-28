#!/usr/bin/env bash
set -euo pipefail
cd experiments/qemu
adb install probe.apk
sleep 5
adb logcat -c
adb shell am start -W -n org.modkit.qemuprobe/.Probe
for i in {1..240}; do
    adb logcat -d -s ModKitQemu AndroidRuntime libc > probe.log
    if grep -qE 'ModKitQemu.*(PASS|FAIL)' probe.log; then break; fi
    sleep 1
done
tail -160 probe.log
grep -q 'ModKitQemu.*PASS' probe.log
