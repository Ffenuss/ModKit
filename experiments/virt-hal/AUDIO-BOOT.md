# Android 15 guest Audio AIDL V2 and boot checkpoint

2026-12-30, branch experiment/avb-store-0950343. QEMU AArch64 TCG executed in the project's APK on the Android 15 x86-64 CI emulator. No physical ARM64 or application acceptance claim.

* [52709599347](https://github.com/Ffenuss/ModKit/actions/runs/52709599347), 889e866. Run audio-v2/build.sh from experiments/virt-hal in a fresh CI checkout. Android 15 r1 snapshots and dependencies in audio-v2/{revisions,native.lock,schemas.sha256}, composer.lock and build scripts. Apache-2.0 AOSP HAL and downmix, tinyalsa BSD and per-component licenses apply. Strict -z defs links separate core, effects and Downmix. Vendor-native install uses original vendor config search instead of APEX-local lookup. No APEX identity is claimed. Service and generated Binder dispatch use identical platform headers and flags. Previous 52707286509 hit SIGSEGV in IFactory_onTransact → AParcel_writeStatusHeader. This crash did not recur with matched flags. Exact causal flag not isolated.
* [52713264017](https://github.com/Ffenuss/ModKit/actions/runs/52713264017), 85fc436. Seven input hashes in audio-product/artifacts.sha256. Actual vendor.img SHA256 1c583df7ee6d6bb6379069cc9c63ddc2b024c2e483d07aa4d88e245e8b2b85f6. checkvintf COMPATIBLE, hal_audio_default_exec, existing hal_audio_service, no new access grants. Playback only, direct StreamPrimary/StreamAlsa transfer, no simulated stream fallback. New vendor partition 96 MiB signed in this experiment. Pinned caches must be restored before later jobs.
* [52713731682](https://github.com/Ffenuss/ModKit/actions/runs/52713731682), 54587309101228930a53b193285d8ae27274f14c. [UART, RSS and scanout](https://github.com/Ffenuss/ModKit/actions/runs/52713731682/artifacts/18225599994). Filtered guest logcat in job, private trace SHA256 bffd8384484d5e78e7ea373fe8ebca48bd34d401f4b53111dd0c76a3cd3b6641. Previous 52710850344 already saw guest init boot completion but could not establish audio policy from an optional log line. The new check requires actual guest Binder lookups from the fixed diagnostic shell and guest init action, independent of outer adb boot signals.

    [  323.990314][    T1] init: processing action (sys.boot_completed=1) from (/system/etc/init/hw/init.rc:1229)
    Service media.audio_policy: found
    Service media.audio_flinger: found
    Service package: found
    Service activity: found
    I SystemServer: Entered the Android system server!
    V SystemServerTiming: StartActivityManager took to complete: 5437ms

Host elapsed ms: AVB floor 3 at 893, init 2109, second stage 7917, observation 580097. Sampled peak QEMU RSS 1685220 KiB. Guest log intervals in seconds from service start through last kernel timestamp, one start and zero logged exits: Zygote 360.940, SurfaceFlinger 355.531, audioserver 357.247, core 358.325, effect 357.990. SystemServer PID 451 observed. This is a bounded interval.

Open issues: audio sink pcm.wav was 44 bytes, so there is no PCM playback proof or verified effect processing. Four identical 640x480 samples (RGB hash d2467d044dd69a10a8139f68a2d8582cf477dac670f8342171dc8bd2f9b2fede) are insufficient to claim Android UI. libEGL PID 1142 failed eglInitialize, and debuggerd logged Failed to create context, error = EGL_NOT_INITIALIZED. art_exec also failed executing dex2oat32. Next capture the failing client processes and EGL loader/DRM paths, inspect ART binaries and ISA selection, and require a changing guest scanout. No guest game run, user package or VM release.
