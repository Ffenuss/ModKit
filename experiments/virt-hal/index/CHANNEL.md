# Secure UART experiment, BSP v1

This is a narrow boot-only capability for the store in README.md. No production RPC, signing key, verified-state flag, AVB response or emulated RPMB. No guest Android or OP-TEE execution. The test APK is debuggable only for CI disk fixture management. Never distribute it.

## Trust model and provenance

The Android OS, the app UID and its signed APK (including the launcher, pinned firmware and QEMU) are trusted. Only the untrusted normal-world VM is in scope. No defense against host debugging, app replacement/data loss, hypervisor flaws, malicious secure firmware, or whole-host state rewind. Keystore-backed records do not prove hardware rollback resistance.

* [QEMU virt](https://www.qemu.org/docs/master/system/arm/virt.html) defaults secure to off. [Pinned QEMU 9.2.0 source](https://github.com/qemu/qemu/blob/v9.2.0/hw/arm/virt.c) assigns UART0 at 0x09000000 and UART1 at 0x09040000. UART1 can be normal-world when secure is off. The launcher fixes secure=on, one CPU, no monitor or reboot, no snapshots, no external network endpoints. See ../../qemu/sources and build.sh for pinned inputs and build. QEMU is GPLv2, see upstream COPYING and component licenses. No QEMU binaries published.
* [OP-TEE world switches](https://optee.readthedocs.io/en/latest/architecture/core.html) allow normal-world requests through SMC. An ordinary TA invocation by itself does not identify early boot. No such invocation or untrusted request forwarding in this test. No claim of physical TrustZone or [RPMB](https://optee.readthedocs.io/en/latest/architecture/secure_storage.html).
* The CI assembly is our own ROM. Pin.java binds the SHA-256 of that exact ROM at APK build time. Trust originates in the host packaged code and exclusive private process pipes. This is **capability authentication**, not public-key attestation. No external device can connect. The one-time 256-bit random bearer value is scoped to this launch, fixed slot 0 and test value 9. No credentials on disk, command line or guest RAM. No general write or provisioning protocol.
* EL3 sends S and echoes the host capability over secure PL011 with value 9. The host consumes the session before checking and committing, closes even on failure, then acknowledges C only after storage success. No further request loop. The ROM copies only its fixed test payload to normal RAM and enters non-secure EL1. The payload emits N on UART0, attempts an X write on UART1, and emits D plus a status. ND1 requires a same-level data abort at the expected instruction and address. ND0 would indicate no such exception and must be distinguished from an abort. The host also checks absence of additional secure bytes and reads back 9. The test watchdog terminates QEMU. No saved VM execution state or post-handoff authority.
* Host unit checks exercise cross-session tokens, consumed permits, corrupt tokens, and a different requested value. The existing disk-restore and HMAC checks are separate from the CPU access check. The 1 MiB file is a synthetic guest disk fixture, not a mounted Android system. The privileged EL1 payload exercises the access boundary without loading any third-party application.

Next require an actual authenticated bootloader integrated with the narrow endpoint. A general update must bind the root, VM, slot, verified descriptor set and successful boot policy. Do not authorize a guest-provided index or replace the TA. Fail closed on missing state or transport. Never transfer control to an untrusted OS before privilege revocation. No system image acceptance inferred.

## Observations

[Run 52512146041](https://github.com/Ffenuss/ModKit/actions/runs/52512146041), bbbc51490782708c3ffab53e93d88b25ae28b50a. Android x86_64 emulator API 29 (PIDs 3384,3463,3554) and 35 (2091,2145,2262), nested QEMU AArch64 Cortex-A57 TCG on both. Actual logs on each:

    uart=EL3_COMMIT_CLOSED_EL1_ND1_NO_SECURE_BYTE
    proof=DISK_3_HOST_9_REJECT_DECREASE_REPLAY_TAMPER_TRUNCATE

The explicit ND1 observation matters: Channel also accepts ND0 with no transmitted byte as a transport denial, which alone would not prove a data abort. Inspect the trace. SHA-256:

    c15c9d429a931cff5c6d47a16fb5be3a684c75651cbf46883ec0eda445082f2f  rom.bin (both)
    05ca27a1cf8e476b182fc8a13158a1db93e26fe401166080f8067dc179104d79  QEMU (29)
    34adbe2c10fdeaf73a26acf0717902dc84ed1249953b92952ecc1cc7dc45f5aa  QEMU (35)

QEMU executable hashes differ across these two independent jobs. No assertion of bit-identical QEMU builds. Disk hashes match README.md. The probe does not authenticate any third-party key or verify vbmeta. Wrong capability tests use random independent secrets, not a wrong AVB signing key. No physical device or complete guest OS tested.
