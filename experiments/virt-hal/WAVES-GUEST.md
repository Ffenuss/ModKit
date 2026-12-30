# Accepted Waves guest test — incomplete

See FRAME-ACCEPTANCE.md for the independent green interactive gate. This test uses the same no-WLAN Android 15 guest, in an Android x86-64 emulator APK with QEMU AArch64 TCG. Neither physical ARM64 nor a final product.

The waves-guest workflow uses actions read-only to obtain artifact 18104044056 from run 52424380743 (ac91c0ed3b14e52707559b1cdf41c6b404166fc2), ZIP SHA256 d642532defd0d8b879ae0537bd235b42e9bd4cc8ab984565edabd6af4e12de42. It verifies both APK hashes and signatures and installs them as ordinary non-priv-app vendor apps in a fresh test product. No signing key or repackage. Source artifact availability depends on GitHub retention. Guest console measured these exact hashes before and after the test:

    062f06ea3be4e942bb0a26d5c1059a55270a44b68cee19c5b708c77d85dfa5ab  /vendor/app/Waves/Waves.apk
    fbe045b4c4cfe7b575aa8d467118fffa9a81af893cc3223ed1184791f6c07f6e  /vendor/app/Manager/Manager.apk

The separate self-targeted guest instrumentation uses Android UiAutomation for visible controls. This is distinct from the host tap bridge already verified with Frame. Assertions require original 20, named 150% profile 15, original 20 and in-guest before/after hashes. Do not treat an instrumentation process launch or an error screenshot as success.

Run 52799824774 launched Control, then NotificationShade held focus. 52804742959 stopped on secure state. 52809092976 vendor passed (f47fbc6), SHA256 380b9f943f6e9f1737cc9273159c3774f96809ab8095782490192a2d91658e1c. Boot 52809573189 (3b31097986e4e1f80e769b7f4cd38f67c3d41fb3) failed. Host sampled peak RSS 2151572 KiB. Guest sys.boot_completed at 646.778372 s. Zygote 1004.85 s, SurfaceFlinger 997.01 s to final kernel record, both one start zero exits. Trace SHA256 3dcdb3c18d7771e3f24f865b05cbadd5d0a3d090f48898b72be91ebee350ea97. Filtered logs: https://github.com/Ffenuss/ModKit/actions/runs/52809573189/artifacts/18266457749

    18:26:22.103 deviceSecure=false keyguardSecure=true deviceLocked=false keyguardLocked=true
    18:27:02.543 deviceSecure=false keyguardSecure=false deviceLocked=false keyguardLocked=false
    18:27:16.542 ANR in com.android.systemui
    Reason: executing service com.android.systemui/.keyguard.KeyguardService, waited 104745ms
    18:27:22.547 keyguard=false
    18:28:28.126 await Открыть Волны root=android
    mCurrentFocus=Window{e4b7467 u0 Application Not Responding: com.android.systemui}

Secure state cleared during passive wait. No unlock or dismissal call was needed in this run. Test stopped without interacting with the dialog. No game damage outcome proven. Next capture SystemUI main-thread lifecycle and CPU/GC time during KeyguardService startup using the private diagnostic stream. Address startup contention before a repeat. Preserve all watchdog and focus checks.
