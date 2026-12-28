#!/usr/bin/env bash
set -euo pipefail
export HOME="$PWD/home" ANDROID_HOST_OUT="$PWD/tools" ANDROID_PRODUCT_OUT="$PWD/work"
export PATH="$ANDROID_HOST_OUT/bin:$PATH"
report() {
    du -B1 -s original work tools home
    du --apparent-size -B1 -s original work tools home
    find home -type f -printf '%f %s %b\n' | grep -Ei 'img|disk|efi|bootconfig|vbmeta' | head -70 || true
    grep -Ei 'error|failed|fatal|required|missing|not found|unsupported|cannot|^.*assemble_cvd.* [EF] ' assembly.log | tail -25 | cut -c1-380 || true
    grep -E 'Maximum resident|Elapsed' metrics || true
    sha256sum -c original.sha
}
trap report EXIT
test "$(uname -m)" = aarch64
find tools -iname '*efi*' -o -name '*gbl*' | head -24 || true
tools/bin/assemble_cvd --help > flags.log 2>&1 || true
grep -E '^ *-(vm_manager|gpu_mode|system_image_dir|bootloader|android_efi_loader|use_overlay|start_webrtc|enable_sandbox|qemu_binary_dir|assembly_dir|instance_dir)' flags.log | head -35 || true
find "$ANDROID_PRODUCT_OUT" -type f | /usr/bin/time -v -o metrics timeout 360 tools/bin/assemble_cvd \
    --vm_manager=qemu_cli --system_image_dir="$ANDROID_PRODUCT_OUT" \
    --gpu_mode=gfxstream --start_webrtc=false --report_anonymous_usage_stats=n > assembly.log 2>&1 || {
    tail -18 assembly.log | cut -c1-380
    exit 1
}
