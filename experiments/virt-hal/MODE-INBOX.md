# Import over private VirtIO and authenticated client — evidence

Branch experiment/avb-store-0950343. Experimental overlay only, no distribution. The previous Files route is preserved. No guest instrumentation, shell installation or privileged installer. No security policy relaxation for other apps.

## What changed

* inbox/build.inc derives two immutable length and SHA-256 pins and the single certificate fingerprint **after** signing and auditing the two original opt-in fixture APKs in that build. CI generates new disposable identities. Never mix APKs, image or hashes across runs.
* inbox-boot/stage.py replaces the public FAT disk in the staged host with a second private virtserialport. SAF-accepted inputs are rehashed before sending. Only 0x41 / 0x42 index the two files. No path from the guest, arbitrary file operations or network. The lifecycle marker and previous exit code cannot trigger a transfer. The existing mode socket is separate. The older staging script still creates a temporary FAT fixture at build time. It is not attached to this VM.
* Guest component in /vendor/app/Inbox has a separate signed package SELinux mapping and character device /dev/vport0p2. ueventd DAC is 0666, SELinux limits appdomain opens, reads and writes to vendor_inbox_app. Check the neverallow in the overlay. The app requests REQUEST_INSTALL_PACKAGES only. The frame header WAV1, slot, length and payload are bounded and checked before PackageManager archive verification. The ephemeral, nonexported content provider supplies a read-only URI to com.android.packageinstaller with a URI grant. Each user tap is separate. A launch is offered only after both installed APKs pass identity and byte checks and canRequestPackageInstalls is false. This is intended behavior, not verified in-guest.
* Bounds tests are JVM tests on the exact two signed APK files. Wrong signer/count, ID and version are negative tests of identity arguments. They do not exercise the Android archive parser on forged APKs. 53110034110 succeeded. 53115256805 and 53115533021 verified the entry activity on the **outer stock API 35 emulator only** and fail-closed tap without a port. In the latter the stand-alone Inbox.apk SHA-256 was 14859d778cb5121cf36542043a03509c1c1ec37326dd6e39507e92e5e39bb085. Only the test harness installs this receiver on the outer emulator. No target game was installed this way.

## Android guest blocker

53110248628 generated Java scope error fixed. 53110968583 and 53113480898 reached guest Launcher and splash then returned. 53115533028 diagnostic grep broken pipe fixed by checking both grants directly. Latest 53115896937 job 164479961391 at 7dd8d1e6a405eb41e14ab1d4946a8ae430ec97fb failed at "Inbox not resumed". Outer Android 15 x86_64 emulator, AArch64 QEMU TCG guest, first host buffer 342.114 s; VMStatus unknown. Import was tapped three times. No received 0x30 marker or matching UART denial was logged. The marker itself depends on the device, so this does not establish whether Activity.onCreate executed. Transfer latency, source grant, install, revocation, mode and cold restart/shutdown unproven. No physical ARM64 data. Do not combine with diagnostic or Files results.

Hashes for 53115896937 only:
* Host.apk c43ced41e51899be8e38faf499dfbea78c12c6cf9e3e60ce341ab3dbffba5537
* Waves-System.gz 11462bfe116dbf0dc861032005eda92e2a21cf7ca30c5692ef478703cb355cac
* Inbox.apk b3a75cea3ba44ab1da0b5958c57d574ebb75737fce96d73d5e6326a23b75c4bf
* manager 41518 bytes 16b20109d06f55a06c7185791a396de9f34633c4a294715e9d03c2ecda8416c3
* game 37422 bytes efa508ad9d2c15ceecd9a5f73543770a2136c28b22d2304589eda7d96763bd16
* kit signer 4816e77a454d8454661e12638acd6a15e8cfde86138bf181ea6630ce2b3e01af

Existing guest /proc/stat windows (last minus first of each four consecutive cpu rows within the same boot): 52919887132 7075 ticks, 52977299852 6861 and 7134, 52994609641 6693 and 7251. In every window delta idle=0 and delta iowait=0. This supports guest saturation during sampling. It does not measure host block latency or identify the current splash failure. No demonstrated boot speedup.

Next isolate lifecycle independently of the port. Use a distinct ordinary UI package and a signature-bound transport service with caller identity verification; keep the device confined to its dedicated domain. Verify the UI and system installer with a local test sender on a stock emulator before another TCG run. Distinguish process start failure from host transport absence and measure end-to-end receipt separately from socket write. Retain the inactive/unknown status until a verified game response.

## Two-service client

b018b5599337b039daf6e95ec6fcb0c4b44c069a CI 53113581234 job 164472684982. Run /usr/bin/python3 test_local.py in local-rights with the dependencies in MODE-LOCAL-CHECKPOINT.md plus JDK 17. Real loopback HTTPS mTLS with default hostname checks and an ephemeral test CA. RightsClient.java compiled against API 35 and ran on JVM against two Python processes. PASS Java client 100 (free), 150 (VIP), -1 (free denied VIP), plus 22 service checks. Test credentials and subject are provisioned by the isolated harness. No server private key is embedded in the client. The signed profile is checked against exact canonical bytes, game, version, profile, certificate, revision, account, session and time. The server redeems atomically. This client pins the prior 53106968588 fixture, deliberately not the new ephemeral kit. No Android runtime TLS/Ed25519 evidence yet, no link to the game UI, no payments or external listeners. Local execution cannot guarantee secrecy of the delivered profile.
