#!/usr/bin/env bash
set -euo pipefail
cd experiments/qemu
adb install probe.apk
pkg=org.modkit.qemuprobe
adb shell run-as "$pkg" mkdir -p files/aosp
for file in kernel ramdisk.img system.img vendor.img; do
    adb push "aosp/$file" "/data/local/tmp/$file"
    adb shell "cat /data/local/tmp/$file | run-as $pkg sh -c 'cat > files/aosp/$file'"
done
verify_inputs() {
    adb shell "run-as $pkg sh -c 'cd files/aosp && sha256sum kernel ramdisk.img system.img vendor.img'" | tr -d '\r' > actual
    grep -v '  kernel-ranchu$' inputs.sha256 > expected
    diff -u expected actual
}
verify_inputs
adb logcat -c
adb shell am start -W -n "$pkg/.Probe"
for i in {1..200}; do
    adb logcat -d -s ModKitQemu AndroidRuntime libc > probe.log
    if grep -qE 'ModKitQemu.*(PASS|FAIL)' probe.log; then break; fi
    if grep -q AOSP_START probe.log && (( i % 10 == 0 )); then
        echo "sample poll=$i"
        adb shell ps -A -o PID,ARGS | awk '/libqemu.so|^ *[0-9]+ org.modkit.qemuprobe/ {print $1}' | while read -r pid; do
            adb shell dumpsys meminfo "$pid" | grep -E 'MEMINFO|TOTAL PSS|TOTAL RSS|^ *TOTAL ' || true
        done
    fi
    sleep 1
done
tail -80 probe.log
adb logcat -d -s AospBoot > serial.log
grep -Ei 'linux version|panic|init|fail|error|virtio|vda|vdb|selinux|zygote|mount' serial.log | tail -100 || true
tail -15 serial.log
verify_inputs
grep -q 'ModKitQemu.*PASS' probe.log
grep -q 'AOSP_END' probe.log
grep -q 'Linux version' serial.log
# The observation can succeed without Android reaching userspace.
