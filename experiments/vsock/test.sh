#!/usr/bin/env bash
set -euo pipefail
adb install experiments/vsock/probe.apk
sleep 4
adb logcat -c
adb shell am start -W -n org.modkit.vsock/.Probe
for n in {1..85}; do
    adb logcat -d -s LocalVsock AndroidRuntime > test.log
    if grep -Eq 'LocalVsock: (PASS|FAIL)' test.log; then break; fi
    sleep 1
done
tail -100 test.log
for cid in 3 4; do
    grep -q "REJECT $cid 224" test.log
    grep -q "REJECT $cid 225" test.log
    grep -q "GFX_OK cid=$cid blue=$((cid*50))" test.log
    grep -q "PIXELS $cid blue=$((cid*50)) bytes=1024" test.log
    grep -q "CLOSED $cid" test.log
done
grep -q 'LocalVsock: PASS' test.log
