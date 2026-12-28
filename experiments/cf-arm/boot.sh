#!/usr/bin/env bash
set -euo pipefail
ulimit -c 0
export HOME="$PWD/home" ANDROID_HOST_OUT="$PWD/tools" ANDROID_PRODUCT_OUT="$PWD/work"
export CUTTLEFISH_CONFIG_FILE="$HOME/cuttlefish/assembly/cuttlefish_config.json"
export CUTTLEFISH_CONFIG_FILE="$(find "$HOME" -type f -name cuttlefish_config.json | head -1)"
driver="$PWD/services.py"
dir="$HOME/cuttlefish/instances/cvd-1"
q="$ANDROID_HOST_OUT/bin/aarch64-linux-gnu/qemu/qemu-system-aarch64"
bios="$ANDROID_HOST_OUT/etc/bootloader_aarch64/bootloader.qemu"
echo "d813f62aa0fe5f4ce0c560f56de8c5ed0a271719945efd8bb191820e3ddda0dd  $bios" | sha256sum -c -
find "$HOME" -name cuttlefish_config.json -type f | head -1 | while read -r cfg; do
    jq '..|objects|with_entries(select(.key|test("^(secure_hals|bootloader|memory_mb|virtual_disk_paths|cpus|guest_enforce_security|bootconfig_supported|android_efi_loader)$")))|select(length>0)' "$cfg"
done
find "$HOME" -type f -name 'bootconfig' -exec sha256sum {} +
"$q" -device help | grep -E 'virtio-(rng|gpu|serial)' | head -20 || true
"$ANDROID_HOST_OUT/bin/secure_env" --help > env-help 2>&1 || true
grep -E 'fd_|_fd |impl |storage_path|not found' env-help | head -30 || true
cd "$dir"
for img in os_composite.img persistent_composite.img; do
    sfdisk -d "$img" | grep 'name=' | sed 's/.*name=//;s/,.*//'
done
sha256sum os_composite.img persistent_composite.img persistent_composite_overlay.img sdcard_overlay.img sdcard.img internal/bootconfig > before.sha
mkdir observation
cd observation
report() {
    grep -ahiE 'U-Boot [0-9]|Linux version |init (first|second) stage|enforcing=1|cryptfs init_user0|avb.*(fail|error)|vbmeta.*(fail|error)|oemlock|Starting kernel|Verified Boot|Booting kernel|zygote.*received signal|surfaceflinger.*received signal|hwcomposer.*received signal|EGL_NOT_INITIALIZED|hostMalloc failed' serial hvc* monitor.log ../kernel.log kernel.log 2>/dev/null | grep -viE 'password|secret|token|credential|private key|key material' | head -32 | cut -c1-220 || true
    df -B1 .
    du -B1 -s .
    grep -ahiE 'fatal|failed|not found|unknown|error|invalid|Check failed' secure.log monitor.log | grep -viE 'password|secret|token|credential|private key|key material' | head -14 | cut -c1-210 || true
    grep -ahiE 'U-Boot [0-9]|virtio.*(console|serial)|oemlock|booting|starting kernel|android boot|secure boot|verified|GBL|Loading Boot|Failed to get blk|bootconfig|[Aa][Vv][Bb]|no supplementary|missing rng|EFI boot|linux version|kernel panic|init first stage|init second stage|fs_mgr|init:.*failed|unknown option|error|failed|cannot|invalid|not found|resetting|could not|unsupported' serial hvc* kernel.log ../kernel.log monitor.log | grep -viE 'password|secret|token|credential|private key' | tail -60 | cut -c1-240 || true
    find .. -iname '*kernel*.log' -type f -exec grep -ahEi 'Linux version|init first stage|init second stage|kernel panic' {} + | head -10 || true
    head -5 serial | cut -c1-180
    grep -E 'Maximum resident|Elapsed' time.log || true
    (cd ..; sha256sum -c before.sha)
}
trap report EXIT
/usr/bin/time -v -o time.log timeout 120 python3 "$driver" "$q" -machine virt,gic-version=3 -accel tcg,split-wx=on -cpu max -m 4096 -smp 4 \
    -nodefaults -no-reboot -nic none -monitor none -serial stdio -display none -bios "$bios" \
    -device virtio-gpu-pci \
    -drive file=../os_composite.img,format=raw,if=none,snapshot=on,id=os \
    -device virtio-blk-pci-non-transitional,drive=os,bootindex=1 \
    -drive file=../persistent_composite_overlay.img,format=qcow2,if=none,snapshot=on,id=persist \
    -device virtio-blk-pci-non-transitional,drive=persist \
    -drive file=../sdcard_overlay.img,format=qcow2,if=none,snapshot=on,id=sd \
    -device virtio-blk-pci-non-transitional,drive=sd \
    -object rng-random,id=objrng0,filename=/dev/urandom -device virtio-rng-pci-non-transitional,rng=objrng0
find .. -type f \( -name serial -o -iname '*kernel*.log' -o -name monitor.log \) -exec grep -ahE 'Linux version |init second stage started' {} + > linux-lines || true
grep -q 'Linux version ' linux-lines
grep -q 'init second stage started' linux-lines
