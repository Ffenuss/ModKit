# Split import and Android compatibility evidence

Code checkpoint e1b1163cc4151659b4e53a3aab2b8765dd52ddff. Evidence applies to individual workflow inputs, not a release or one common signing identity. Do not distribute CI test keys, credentials or APKs.

## Guest import

Stock outer Android 15 tests 53118481980, 53122431186, 53124787393 and 53138441240 exercised the regular UI with a separate, signed fixture provider containing the two source frames. No guest transport claims for these runs. Missing provider denied; 20 JVM boundary checks include wrong signer arguments, package, version, size, truncation and corrupted payload. 53138441240 measured 56 and 27 ms for the local fetch and hash. These are not TCG timings.

In the VM the ordinary app dev.modkit.inbox has no device label. Its non-exported Share grants a temporary read-only URI only to com.android.packageinstaller. The separate dev.modkit.transport provider enforces a signature permission, caller package and UID signature and two bounded slots. The UI checks the provider signer, input digest, length, package, version and signer before requesting installation and re-reads both installed APKs before declaring success. No privileged installer or guest shell is used. The guest build excludes LocalPair; only the transport and receiver are bundled, not the games. SAF on the host supplies the release-matched original pair. 

Evidence chain:

* 53119768710 displayed the separate Activity. 53122801394 returned to Launcher during provider acquisition. 53124787321 recorded the unstable Binder acquisition failure and two enforcing activity_service find denials. The custom app domain lacked ActivityManager lookup. Standard service discovery only was added; no broad grants. An unstable provider client keeps the UI alive during provider loss.
* 53129662086 showed PORT 2 (ENOENT). Linux 6.6 drivers/char/virtio_console.c uses vdev->index, not a serial-only ordinal. Block, RNG, GPU precede serial. This fixed topology requires vport3p1 for status and vport3p2 for import. 53133783532 confirmed the node, but PORT 13 and enforcing write denial from MLS-categorized vendor_inbox_app to vendor_inbox_port:s0. No MLS exception was added.
* 53135764580/53135764595 exposed transient Settings and ANR handling. Production import uses read-only O_NOFOLLOW, 0444 and neverallow write. QEMU v9.2.0 qapi/char.json VSERPORT_CHANGE open for device pairrx triggers only the exact two host-pinned frames. One open per user selection, bounded queue. No guest-provided pathname. 53138441256 reached Installing then Settings. The final harness returns via Navigate Up only after repeated source settings frames.
* **53141654578 job 164560571169 passed** on API 35 x86_64 emulator hosting AArch64 TCG. Both connections and both INSTALL taps were logged. Guest boot to first host frame 390.514 s, first source warning poll 106.39 s, manager to game prompt 162.76 s, game to verified pair 112.16 s, after revocation 38.90 s. Host socket writes 0–1 ms do not measure end-to-end delivery. The final crop hash 5de8ce5394c1e8a79ccd22042d1c42653c81d8ea940142bde954e8ba0a348c50 showed «Оба приложения проверены», «Разрешение установки отключено», «Открыть менеджер». netstats and content_capture lookups remain denied. AVB, FBE and MLS were not disabled. No independent full cold-disk security attestation in this gate.

SHA-256 for 53141654578 only:

* Host.apk 6595158 bytes ab6fa8e5ae11999d806c38a1de0879a192b2f9a2f7e3dc62bae5c95f69b1bede
* Waves-System.gz 693183384 bytes 7f58c7392bcbdd140daa5ddb2537e2665771156b184913b50cd65e3f8097c8fc
* Manager 41518 bytes e23a229978390b83d07a024445343dbfa4552cfd90f4d7666d4f1a0c27f68089
* Game 37422 bytes 5c1eb8d417979ad16961f7f7ab689bb4685dcf47caa116c0fe8fd9ffd76bc870
* Kit signing certificate 5fe2ce44c611096eaab050376cdc51e44e60c3b3d73d15504c08a2e63a604e35

## Host pages

See https://developer.android.com/guide/practices/page-sizes . 53118443916 both ABIs passed in dedicated signed probe APKs. PT_LOAD alignment and congruence >= 0x4000 and protection envelope for GNU_RELRO checked for 4 and 16 KiB. Raw start is allowed within a page only when the entire rounded range touches the single intended RW LOAD; no unrelated writable bytes. zipalign -c -P 16 -v 4 passed. The x86_64 host APK in 53141654578 also passed the archive and ELF checks. ARM64 probe library SHA-256 725031aaae8513daacbf9677db9a5d7318a150e120f8898bb63ba26524f49a0f, x86_64 af22824ccf5257c244a8b8541736288ea5fd4c9ea1cb3828a454938ea3f832a1. API 36 google_apis_ps16k x86_64 guest-of-CI emulator getconf PAGE_SIZE=16384 and app sysconf=16384; extracted QEMU --version returned 9.2.0. This was not a nested guest boot on API 36, a measurement on iQOO or physical ARM64.

## Client

53119410895 job 164491056458 passed the earlier API-independent checks and a real API 35 emulator client. Two ephemeral loopback services, temporary client credentials only, adb reverse for local test networking. No remote deployment. Android logs PASS free, vip, tier, tls, binding, replay, tamper, expiry (32s wait), revocation, outage. Server checks the current epoch atomically at redemption. API 35 AndroidKeyStore could not parse the external Ed25519 public keys. Explicit Bouncy Castle provider for signature validation only, no system provider changes. Ubuntu libbcprov-java jar SHA-256 5e0be358a7038ddae4fdad253b20aa7beb6cc261d70069b703b7f3e16d109ea6. Respect signed nbf even across a clock boundary. This test uses the fixed earlier game identity from MODE-LOCAL-CHECKPOINT.md; no cross-kit authorization or integration with the new guest. Never claim local profile secrecy.

## Remaining acceptance

The new gate ends at Open manager. Validate live status separately: MLS on the independent status port may also reject guest writes. No exemptions. Verify live game and profile, signed identities, 20 → 15 → clean stop → cold start on same encrypted disk → 15 → 20, FBE/AVB/SELinux evidence, screen and timing in a single actual ARM64 Android host run. Device and page size unverified. No new package for end users.
