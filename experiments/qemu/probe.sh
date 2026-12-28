#!/usr/bin/env bash
set -euo pipefail
cd experiments/qemu
# Reference only: the outer emulator is an x86_64 AOSP AVD.
adb shell cat /proc/bootconfig | grep -E '^androidboot\.(hardware |boot_devices |console |fstab_suffix |qemu |slot_suffix )' || true
adb shell 'ls -l /dev/block/by-name' | grep -E 'metadata|system |vendor |vbmeta|userdata|super ' || true
for prop in ro.hardware.egl ro.hardware.vulkan ro.hardware.gralloc ro.hardware.hwcomposer ro.boot.hardware.gltransport ro.opengles.version; do
    echo "AVD $prop=$(adb shell getprop "$prop")"
done
adb shell dumpsys SurfaceFlinger | grep -m1 'GLES:' || true
adb install probe.apk
pkg=org.modkit.qemuprobe
adb shell run-as "$pkg" mkdir -p files/aosp
for file in encryptionkey.img kernel ramdisk.img system.img vendor.img; do
    adb push "aosp/$file" "/data/local/tmp/$file"
    adb shell "cat /data/local/tmp/$file | run-as $pkg sh -c 'cat > files/aosp/$file'"
done
verify_inputs() {
    adb shell "run-as $pkg sh -c 'cd files/aosp && sha256sum encryptionkey.img kernel ramdisk.img system.img vendor.img'" | tr -d '\r' > actual
    grep -v '  kernel-ranchu$' inputs.sha256 > expected
    diff -u expected actual
}
verify_inputs
adb push blank.gz /data/local/tmp/modkit-blank.gz
modes=${PROBE_RAM:-1024 2048}
case "$modes" in 1024|2048|"1024 2048") ;; *) exit 2 ;; esac
previous=""
for ram in $modes; do
echo "BEGIN RAM=$ram"
if [[ "$previous" = 1024 ]]; then
    adb shell am force-stop "$pkg"
    adb shell run-as "$pkg" mv files/aosp/userdata.raw files/aosp/first.raw
fi
previous=$ram
if [[ "$ram" = 2048 ]]; then
    adb shell run-as "$pkg" touch files/aosp/large
fi
adb shell "cat /data/local/tmp/modkit-blank.gz | run-as $pkg sh -c 'set -C; gzip -dc > files/aosp/userdata.raw'"
disk_hash() {
    adb shell run-as "$pkg" sha256sum files/aosp/userdata.raw | cut -d' ' -f1
}
test "$(disk_hash)" = "$(cat userdata.sha)"
adb logcat -c
adb logcat -s AospBoot ModKitQemu GuestDisplay > "stream-$ram.log" &
stream=$!
adb shell am start -W -n "$pkg/.Probe"
parent=$(adb shell pidof "$pkg" | tr -d '\r')
(
    for n in {1..330}; do
        [[ ! -f "end-$ram" ]] || break
        adb shell ps -A -o PID,PPID,RSS,NAME | awk -v p="$parent" -v n="$n" '$1==p || $2==p {print "rssSample",n,$0}'
        sleep 1
    done
) > memory.log &
sampler=$!
for i in {1..325}; do
    adb logcat -d -s ModKitQemu AndroidRuntime libc > probe.log
    if grep -qE 'ModKitQemu.*(PASS|FAIL)' probe.log; then break; fi
    if grep -q AOSP_START probe.log && (( i <= 9 || i % 10 == 0 )); then
        echo "sample poll=$i"
        parent=$(adb shell pidof "$pkg" | tr -d '\r')
        adb shell ps -A -o PID,PPID,NAME | awk -v p="$parent" '$1==p || $2==p {print $1}' | while read -r pid; do
            echo "pid=$pid parent=$parent"
            adb shell dumpsys meminfo "$pid" | grep -E 'MEMINFO|TOTAL PSS|TOTAL RSS|^ *TOTAL ' || true
        done
    fi
    sleep 1
done
touch "end-$ram"
wait "$sampler"
kill "$stream" || true
wait "$stream" || true
awk '$2%5==0 && $6=="libqemu.so"' memory.log
grep -E 'SF_START|SF_EVENT|AOSP_END' probe.log || true
grep -E 'GuestDisplay|HVC1 bytes=' "stream-$ram.log" || true
tail -80 probe.log
awk '{if($5>max[$3])max[$3]=$5} END {for(pid in max)print "Max sampled RSS KiB",pid,max[pid]}' memory.log
head -26 memory.log
grep 'AospBoot' "stream-$ram.log" > serial.log
grep -Ei 'oom.kill|out of memory|killed process|lmkd|lowmemorykiller|system_server|systemserver|boot_completed|oom_reaper|memory pressure|service .zygote. (has pid|.pid)|restart zygote|service .surfaceflinger. .pid' serial.log | head -100 || true
grep -B10 -m1 "Service 'zygote' .*received signal 9" serial.log || true
grep -Ei 'first stage|metadata|mount|fs_mgr|selinux|zygote|apex|fatal' serial.log | head -45 || true
grep -Ei 'linux version|panic|init|fail|error|virtio|vda|vdb|selinux|zygote|mount' serial.log | tail -100 || true
grep -E 'init:|fs_mgr|avb|verity|EXT4|reboot:' serial.log | tail -85 || true
grep -Ei 'super|vbmeta|init:|mapped|dm-|EXT4|erofs|avb|verity|selinux|zygote|reboot:' serial.log | head -115 || true
grep -Ei 'virtio_blk.*logical blocks|init_user0|mountFstab|encryptFstab|metadata_encryption|mount.* /data|keymaster|fscrypt|enforcing=1|start.*service .zygote' serial.log | head -90 || true
grep -Ei 'vdc|vdd|init_user0|vold:|vold/|fscrypt|keymint|keymaster|keystore|zygote|artd|dex2oat|enforcing=|failed to read vbmeta' serial.log | tail -100 || true
grep -Ei 'virtio.gpu|drm|gralloc|composer|surfaceflinger|abort message|libEGL|hwcomposer|renderengine|gfxstream|goldfish|vulkan|libGLES|mapper|allocator|hwc|display' serial.log | head -140 || true
grep -Ei 'abort message|EGL|HWC|FATAL|composer|gralloc|surfaceflinger.*signal 6' serial.log | tail -55 || true
grep -Ei 'virtio_gpu_cmd|system.server|systemserver|boot_completed|zygote.*signal|surfaceflinger.*signal|abort message|fatal signal|crash_dump|egl.*fail' serial.log | tail -85 || true
tail -35 serial.log
if test "$(disk_hash)" != "$(cat userdata.sha)"; then echo "userdata changed"; fi
verify_inputs
grep -q 'ModKitQemu.*PASS' probe.log
grep -q 'AOSP_END' probe.log
grep -q 'Linux version' serial.log
grep -q 'init first stage started' serial.log
grep -q 'init second stage started' serial.log
grep -q 'enforcing=1' serial.log
grep -qE 'vdc.*(1073741824|2097152|1.07 GB|1.00 GiB)' serial.log
grep -q 'cryptfs init_user0.*exited with status 0' serial.log
echo "END RAM=$ram"
done
# No boot_completed assertion. Outcomes are diagnostic.
