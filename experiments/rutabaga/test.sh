#!/usr/bin/env bash
set -euo pipefail
adb install experiments/rutatest/probe.apk
sleep 4
adb logcat -c
adb shell am start -W -n org.modkit.rutatest/.Probe
for n in {1..85}; do
    adb logcat -d -s RutaDRM AndroidRuntime libc DEBUG gfxstream > test.log
    if grep -Eq 'RutaDRM: (PASS|FAIL)' test.log; then break; fi
    adb shell ps -A -o RSS,NAME | awk '/libvm.so/{print $1}' >> samples
    sleep 1
done
tail -160 test.log
awk '$1>m{m=$1} END{print "sampled RSS KiB",m}' samples
grep -q 'DRM roundtrip=2 bytes=4096' test.log
grep -q 'RutaDRM: PASS' test.log
