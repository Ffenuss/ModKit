# Accepted Waves guest test — emulator acceptance passed

Latest results below supersede the initial failure. Physical ARM64 acceptance remains outstanding.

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

## Accepted guest scenario, run 52841302817

Code c5be67cd4a12eab0f39fdbe9b371d435ba24e013. Vendor build 52840848862 (42cd1e7474ed884f213eca3252c76cec6a33d2f3), vendor SHA-256 628e261bf31284606cb953d1e1839d75d652fd5580a5ea292984b0d79b97f125.
https://github.com/Ffenuss/ModKit/actions/runs/52841302817/artifacts/18278924998
activation-logs ZIP 176198 bytes SHA-256 1faa1943669631f924af10996e61571cd508a33768acbf56fd2bfa53688180ea.
Guest trace (filtered output in CI, full trace not published) SHA-256 31f76aa1541bad0c884ffbdcf48e5fedf740089b5473aaf42e498de86e679f16.

API 35 x86_64 Android emulator running the host probe APK. Single AArch64 TCG CPU, 1536 MiB guest RAM. AVB floor 3, 1359 ms to verification, init 3182 ms, second stage 9671 ms, sys.boot_completed=1 at 526.831364 guest seconds. Host observation 1560059 ms, sampled QEMU peak 2159808 KiB. Zygote and SurfaceFlinger each started once with zero exits through 1022.47 and 1012.09 guest seconds respectively from service start to last kernel record. No observed SystemUI/Keyguard ANR in the filtered successful run. Both hashes at top checked twice in guest. No reinstall, data clear or APK editing. The installed pair are vendor app copies with ordinary application manifests. No privileged modifications to the pair.

Visible Android UI assertions (guest clock):
- 21:31:28.050 original strike left wave 1 HP 20.
- Selected boost, SeekBar midpoint, checked the explicit 150% summary and saved Morning in slot A. 21:33:49.496 strike left wave 1 HP 15.
- 21:34:13.993 force-stop of both fixture processes and pidof checks complete. Restarted manager, opened game and selected the saved Morning profile, 21:36:12.974 HP 15 without another hit.
- 21:37:15.830 returned to original HP 20. The last navigation had an ambiguous false IPC acknowledgement but its visible postcondition passed. No action retries. This is a process restart, not a VM reboot.

Four raw QMP RGB payload SHA-256 values (ready, baseline, profile, return). All 360x640, raw PixelCopy and SurfaceRGB comparisons reported mismatch=0. Reopened HP is a fifth UI assertion without a separate fifth screenshot.

    b690fbf31b202b48102aba8fac214b4e94f3368240a6f4cfeadffca64ba4e26b
    49561819395872311d2b79dbc8269e7ec1c759c32951dc1e6050214af50dcf03
    5760436e6caab27cb4ceb41ea3acc1ccf2f19096cece45d2a2fdb24a0341378a
    fa04b5b12e1a66b11a45fbdd509111487fd96534831bf3a0ae2dcdce91be9930

### Contention and scope

Earlier 52809573189 showed KeyguardService waiting 104745 ms. With stock Android low-memory configuration for the small board, 52824842827 reached the original 20, but host capture ended before profile creation. 52835566777 showed accessibility acknowledgement failure followed by a successful START in ActivityTaskManager. The current driver validates resulting visible state instead of treating Binder's immediate acknowledgement as authoritative. It dispatches each hit once. Reduced sampling and EGL log overhead, kept the previous Android hardware timeout factor 5, Keyguard, watchdog, MLS, AVB and FBE. The host recording window increased to cover the longer sequence.

In 52841302817, uptime 282.97 to 663.78 s, loadavg 1m 4.67 to 15.29, idle 28 to 28 ticks, iowait 24 to 27 ticks, MemAvailable 925648 to 493360 KiB, pgmajfault 3520 to 5293. Zygote GC wait 5.408 s and system_server class-link GC wait 3.048 s. A four-thread Binder pool reported starvation for 559 ms during relaunch. Consistent with CPU and scheduling pressure, not sustained disk wait. These samples do not prove a unique cause or permanent ANR resolution. No physical ARM64 result, usable gameplay rate or general third-party compatibility implied. Host input bridge tested separately in Frame; Waves actions used isolated Android instrumentation on visible guest controls. No distribution.
