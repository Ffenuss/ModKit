#!/usr/bin/env bash
set -euo pipefail
cd experiments/cf-ndk
adb install probe.apk
adb logcat -c
adb shell am start -W -n org.modkit.rutatest/.Probe
for i in {1..25}; do
    adb logcat -d -s CFNative libc DEBUG AndroidRuntime > observation
    if grep -q 'CFNative.*END' observation; then break; fi
    sleep 1
done
grep -E 'CFNative|Fatal signal|Abort message|seccomp' observation | head -35 || true
grep -q 'CFNative.*NDK_CONTROL_OK' observation
grep -q 'CFNative.*HELP_OK' observation
