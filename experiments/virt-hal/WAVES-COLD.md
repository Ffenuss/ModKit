# Waves guest disk persistence

[Run 52864940843](https://github.com/Ffenuss/ModKit/actions/runs/52864940843) at a9f39397620c8ac4e276de64b9fd04960d9325de, artifact 18290181665 (short retention). Vendor 7ec25c9215b6d08d0f56d64b60c5b6afe46c1c1f built by 52859110341, SHA256 7f9d97fe180143d12ad16414eee52b304d9828484f1c51ff900484ff836fb60a.
Android 15 x86_64 emulator host, app-private QEMU TCG ARM64 guest. One install and disk copy. Two host instrumentation invocations, distinct QEMU processes and guest boot UUIDs, same raw disk and rollback ledger. No snapshot. Guest init.rc boot_completed action at 483.165 and 292.137 guest seconds. RSS sampler appends across passes, second peak cumulative. Host elapsed times include test actions and shutdown.

Guest framework shutdown via svc power shutdown. Both passes reached EXT4 unmount of dm userdata and metadata, post-umount sync and kernel halt before private QMP quit with process exit zero. Shutdown status suffix :2 persists, so no assertion of a timeout-free unmount of every mountpoint. Earlier 52848408988 had an explicit umount timeout and QEMU waiting on a halted CPU. 52854062774 stopped on second keyguard. 52859529173 lacked a clean shutdown. Current harness waits for foreground focus and nonsecure Android dismissal, bounds host polling and refuses a secured guest. No claim of repeatable timing.

First pass verifies original hit and named A Morning at 150%, including process restart. Second pass only opens existing Morning and original. It checks retained HP without striking again. UI automation and read-only vendor APK pair are CI fixtures. Six QMP scanouts compared with host Surface via PixelCopy. The host viewer samples frames, not continuous interactive gameplay.

Selected distinct log lines (same APK hashes checked twice per pass):
```
INSTRUMENTATION_RESULT: proof=FIRST_STAGE floor=3 avb_ms=1221 init_ms=3046 second_ms=9095 observed_ms=1038363
sampled QEMU peak RSS KiB 2159552
[ 1035.831412][    T1] init: powerctl_shutdown_time_ms:11301:2
[ 1035.848515][    T1] reboot: System halted
COLD_encrypted_file_Enforcing
062f06ea3be4e942bb0a26d5c1059a55270a44b68cee19c5b708c77d85dfa5ab  /vendor/app/Waves/Waves.apk
fbe045b4c4cfe7b575aa8d467118fffa9a81af893cc3223ed1184791f6c07f6e  /vendor/app/Manager/Manager.apk
12-31 00:02:12.993  1628  1652 I WaveProof: CE saved=false
12-31 00:03:46.200  1628  1652 I WaveProof: original Волна 1 · здоровье 20
12-31 00:05:58.727  1628  1652 I WaveProof: profile Волна 1 · здоровье 15
12-31 00:07:26.460  1628  1652 I WaveProof: reopened Волна 1 · здоровье 15
12-31 00:08:32.644  1628  1652 I WaveProof: return Волна 1 · здоровье 20
pass=1 guest=BOOT_UUID_7ccc308d-8b31-470d-9fc4-5ceb0f0a2d7a disk=65067:344638:2803892224
4422cc7b9ed194f0288afdd8477feb4213a983977dcfbbbd9f280b9ca28e880b  android.log
INSTRUMENTATION_RESULT: proof=FIRST_STAGE floor=3 avb_ms=1216 init_ms=2833 second_ms=8874 observed_ms=729539
sampled QEMU peak RSS KiB 2216484
[  727.662088][    T1] init: powerctl_shutdown_time_ms:10020:2
[  727.676836][    T1] reboot: System halted
12-31 00:16:24.839  1388  1407 I WaveProof: CE saved=true
12-31 00:19:53.853  1388  1407 I WaveProof: persisted Волна 1 · здоровье 15
12-31 00:20:48.266  1388  1407 I WaveProof: restored Волна 1 · здоровье 20
pass=2 guest=BOOT_UUID_eb3f4266-45ab-4aa2-85e7-fa83f7a87894 disk=65067:344638:2803892224
3130602e404d4679c0923b3a67dcece4010a5036594a4088ee566affa04ca672  android.log
PixelCopy 0 360x640 mismatch=0
PixelCopy 1 360x640 mismatch=0
PixelCopy 2 360x640 mismatch=0
PixelCopy 3 360x640 mismatch=0
PixelCopy 4 360x640 mismatch=0
PixelCopy 5 360x640 mismatch=0
QMP scan0.ppm 360 640 fbd4f99acbfa8c202339dc00836e87a5f93b61aff147365a35b7fe08ec024d5c nonblack 689920 sample_colors 203
QMP scan1.ppm 360 640 dbf99e171d3e73bb0a671c7f14a5a1a53b1efab0de8e17a25ffd0ad3a66b8388 nonblack 690344 sample_colors 202
QMP scan2.ppm 360 640 2fb716649240d94bf96aeaf2e404f3d18d4c87d61010925f903e6ef057fde126 nonblack 690560 sample_colors 228
QMP scan3.ppm 360 640 4274895ad325346441318acc06fc2c6fe015e4ff23da2e10f62d62015ade39b6 nonblack 690344 sample_colors 205
QMP scan4.ppm 360 640 89c602cf9215c4c7096f4c5fd99e0bcd5f1c5ed5d9b84d070880ad2270e31d9f nonblack 690560 sample_colors 229
QMP scan5.ppm 360 640 b5e858697ad992efd77f9ebc92ec50fbeaade46b6696b8a2d09e47a1ba49f7fd nonblack 690344 sample_colors 206
```

Separate host intake source f50a732, CI 52848481080 compiled and signature-checked only. No permissions, no distribution. SAF intake stages pinned APKs privately. Still required: on-device picker tests, validated profile transfer, explicit guest PackageInstaller flow independent of vendor fixtures, production launcher and persistent storage outside cache. No physical ARM64 Android host available. No user delivery.
