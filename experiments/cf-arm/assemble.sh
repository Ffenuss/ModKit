#!/usr/bin/env bash
set -euo pipefail
export HOME="$PWD/home" ANDROID_HOST_OUT="$PWD/tools" ANDROID_PRODUCT_OUT="$PWD/work"
export PATH="$ANDROID_HOST_OUT/bin:$PATH"
report() {
    grep -E 'capability_query|/dev/kvm|/dev/vhost|/usr/lib/cuttlefish|qemu-system|/proc/cpuinfo|/dev/net/tun|/dev/vsock|/sys/module/kvm' host.trace* | tail -24 | cut -c1-250 || true
    du -B1 -s original work tools home
    du --apparent-size -B1 -s original work tools home
    find home -type f -printf '%f %s %b\n' | grep -Ei 'img|disk|efi|bootconfig|vbmeta' | head -70 || true
    grep -Ei 'error|failed|fatal|required|missing|not found|unsupported|cannot|^.*assemble_cvd.* [EF] ' assembly.log | tail -25 | cut -c1-380 || true
    grep -E 'Maximum resident|Elapsed' metrics || true
    sha256sum -c original.sha
}
trap report EXIT
test "$(uname -m)" = aarch64
ulimit -c 0
ls -l /dev/kvm /dev/vhost-vsock /dev/net/tun /dev/vsock || true
find tools -iname '*.efi' -o -name '*gbl*' -o -name '*capability*' -o -name 'qemu-system-aarch64'
ldd tools/bin/aarch64-linux-gnu/qemu/qemu-system-aarch64 | grep 'not found' || true
tools/bin/aarch64-linux-gnu/qemu/qemu-system-aarch64 --version || true
grep -hE 'Flags|Features' /proc/cpuinfo | head -1 || true
strings tools/lib64/libcuttlefish_host_config.so | grep -E 'capability_query|/dev/kvm|/usr/lib/cuttlefish' | head -8 || true
tools/bin/assemble_cvd --help > flags.log 2>&1 || true
grep -E '^ *-(vm_manager|gpu_mode|system_image_dir|bootloader|android_efi_loader|use_overlay|start_webrtc|enable_sandbox|qemu_binary_dir|assembly_dir|instance_dir)' flags.log | head -35 || true
find "$ANDROID_PRODUCT_OUT" -type f | /usr/bin/time -v -o metrics timeout 360 strace -ff -e trace=%file -o host.trace tools/bin/assemble_cvd \
    --vm_manager=qemu_cli --system_image_dir="$ANDROID_PRODUCT_OUT" \
    --gpu_mode=gfxstream --start_webrtc=false --report_anonymous_usage_stats=n > assembly.log 2>&1 || {
    tail -18 assembly.log | cut -c1-380
    exit 1
}
