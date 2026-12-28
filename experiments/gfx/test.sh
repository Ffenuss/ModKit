#!/usr/bin/env bash
set -euo pipefail
adb install experiments/gfx/probe.apk
sleep 4
adb logcat -c
adb shell am start -W -n org.modkit.graphics/.Probe
for i in {1..35}; do
    adb logcat -d -s HostEGL AndroidRuntime > egl.log
    if grep -Eq 'HostEGL.*(PASS|FAIL)' egl.log; then break; fi
    sleep 1
done
adb logcat -d | grep -Ei 'gfxstream|libEGL|Fatal signal|Abort message|librender.so' | tail -55 || true
cat egl.log
grep -q 'HostEGL.*PASS' egl.log
