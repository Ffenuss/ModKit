# Android 15 virt encrypted-data boot checkpoint

Scope: private disposable VM in a normal APK, Android 15 x86-64 emulator, TCG AArch64 guest. No physical ARM64 result. No distribution. No change to the signed system's BPF service, APEX or platform checks.

## Why the network loader was missing

Run 52529834450 reached second stage with read-only /data and failed cryptfs init_user0. apexd-bootstrap at 15.316305 and apexd at 35.271064 found /system/apex/com.android.tethering.capex. Global apexd.status=activated at 38.477 did not establish activation of that individual module. The terminal reboot reason was netbpfload-missing.

SDK 35 r02 audit runs 52531646842 and 52531848675 (../capex/audit.sh), SHA-256:

- com.android.tethering.capex 8de0ff6c070fcf2b1189a4048e59f13b80fe6f1f5452aa4eb0327c3c9a23c080
- original_apex ac41b57c71de0c9913e07a9fbd767b0c1b589ee75d507db0cf6fe1f56507e069
- ARM64 bin/netbpfload b0e3dc11e765ea33ccf2ff6071e234c0cdae124cd5debd5f9bb7c59e4a9c396e

/system/etc/init/netbpfload.rc lines 18,23,87 define the fail-closed bpfloader fallback (/system/bin/false) and execute the service. The module's etc/netbpfload.35rc lines 1,8,9 override it with /apex/com.android.tethering/bin/netbpfload (failure reason bpfloader-failed). The observed fallback indicates the override was unavailable. Android requires writable encrypted /data/apex/decompressed and activation before perform_apex_config and load_bpf_programs. The missing writable /data is a prerequisite failure. An individual decompression errno was not captured.

- https://source.android.com/docs/core/ota/apex
- https://android.googlesource.com/platform/system/core/+/refs/tags/android-15.0.0_r1/rootdir/init.rc
- https://source.android.com/docs/security/features/encryption/metadata

## Storage integration

Use storage/vendor.sh and install.py via the vendor job at 1a559ec51f5de0c4a46a66505f65824c10957d4e. SDK vendor software KeyMint V3, SecureClock, SharedSecret declarations and dependency walk. No hardware security claim. KeyMint executable SHA-256 d8a4f10b3965b0e9db862c5b6d475831a5ca05bbfc1fc53d2681dd511b955562. HIDL Gatekeeper 1.0 was rejected by FCM 202404 (52592887578). A compatible AIDL Gatekeeper remains outstanding.

The new vendor starts vendor.keymint-default on early-fs and runs early/late mount_all. Only fresh disposable userdata is formattable in this experiment. Run 52595576526 exposed legacy metadata encryption options and generic vd_device labels. Added first API 35, dm-default-key options format 2 and dedicated metadata/userdata device labels. Run 52600095300 passed offline policy and VINTF validation. Unsigned vendor SHA-256 c3359003d3bb516d4db0ece3a36c64e9db1e3aeba16111870ed4f2b1bb564e48.

## Runtime failure

.github/workflows/apexboot.yml at a9e61de71bcac7490776bd33c47b6760cb15fb1c, run 52600594332 failed the progress gate. Logs https://github.com/Ffenuss/ModKit/actions/runs/52600594332/artifacts/18178242602 (limited retention). Extraction 52602049079 at 54101323dc8430684ce94de6488b745f251d45ac succeeded. Host sampled QEMU peak RSS 552584 KiB.

    proof=FIRST_STAGE floor=3 avb_ms=1430 init_ms=3043 second_ms=12229 observed_ms=140157
    [   10.295957][    T1] init: init second stage started!
    [   25.809635][  T122] servicemanager: getDeviceHalManifest: Successfully processed VINTF information
    [   33.999634][  T160] DEBUG:     1: system/security/keystore2/src/globals.rs:342: Cannot connect to Keymint
    [   34.000756][  T160] DEBUG:     3: Binder transaction error NAME_NOT_FOUND.

At 138.108180 vold still requested android.system.keystore2.IKeystoreService/default. This run stalled earlier than the BPF trigger. No evidence of a successful encrypted mount, init_user0, network APEX activation, Zygote or UI.

Next capture the actual vendor.keymint-default process start, linker stderr and Binder registration before synchronous late mount. Distinguish a missing runtime VINTF instance from an executable startup failure. Successful manifest parsing alone proves neither registration nor accessibility. Keep FCM, SELinux, AVB, FBE and the BPF failure gate intact. Require positive encrypted mount, init_user0, individual tethering activation and real bpfloader exit 0 before calling this resolved.
