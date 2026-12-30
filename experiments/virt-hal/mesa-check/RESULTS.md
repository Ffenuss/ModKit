# Android 15 virt guest — interpreted GLES

Branch experiment/avb-store-0950343. Internal CI only. No guest ADB, JIT permission or changes to AVB, encryption or enforcing mode.

## Provenance and reproduction

1. Run .github/workflows/softpipe.yml with softpipe/build.sh (75cd3ec, run 52665029683). Android API 35 arm64, NDK 27.2.12479018, Meson 1.5.2. Use Android EGL DRI2, kms_swrast and Gallium softpipe without LLVM. The Android 15 fork 943e5e6813ddadf746cf4276c2593079a0cfd8f8 failed the swrast build (52659750540). Use [Mesa 24.1.7](https://docs.mesa3d.org/relnotes/24.1.7.html), archive SHA256 ecd2e7b1c73998f4103542f39c6b8c968d251637ccc8caa42641aecb86cd2566. Preserve upstream notices and component exceptions (MIT and other licenses, docs/license.rst SHA256 a00275a53178e2645fb65be99a785c110513446a5071ff2c698ed260ad917d75).
2. Android minigbm carries metadata in addition to the RGB plane. See source audits 52664738686 and 52664917191. Backport the single-plane RGB handling in [25.3.6](https://docs.mesa3d.org/relnotes/25.3.6.html) (archive 59217efeac3b64e7ced958324b9db7494f1e0741aeb22d780276514cc1b8f206). Keep YUV separate. Patched u_gralloc_fallback.c SHA256 cf061ac20ca49b2b8206f9fb14678d485a92bc507b5dbfcc635044ff86e92917.
3. mesa-vendor.yml (7bf399a, 52665413183) checks library hashes in mesa-bsp/install.py. PCI discovery uses sysfs_gpu labels for the specific GPU identity attributes in gpu.genfs. No blanket sysfs grant. vendor.img SHA256 ce43855cbb9856ac561d84a9bfdb2b80f4c34185d521da874ce63a595c14c823.
4. mesa-boot.yml consumes pinned CI caches. Rebuild prerequisites if caches expire. QEMU TCG in a test app on Android 15 x86-64 emulator, guest AArch64. Earlier run 52663421352 reached RenderEngine softpipe OpenGL ES 3.1 but aborted on a writable RGBA 128x128 Skia image. Run 52665742244 (fabe97e) samples the QEMU display via app-private Unix QMP. PPM validation and pixel counts alone cannot identify Android UI. Lifecycle checks require 60 seconds, one start and no recorded exits per service plus separate SystemServer and renderer evidence.

## Measured result

[Boot log](https://github.com/Ffenuss/ModKit/actions/runs/52665742244), [UART and captures](https://github.com/Ffenuss/ModKit/actions/runs/52665742244/artifacts/18206471510). CI failed as required. Guest trace SHA256 8b41c211d941625b6acef753601c5da7c6be55a15571efdfa972c80aa463a4ef (filtered excerpts in log only). AVB floor 3, AVB 1224 ms, init 2434 ms, second stage 8936 ms, observation 210003 ms, sampled QEMU peak RSS 1600368 KiB.

    I RenderEngine: renderer  : softpipe
    I MESA    : linear RGB import: descriptors=2 planes=1
    I SystemServer: Entered the Android system server!
    I SystemServer: Reading configuration...

SurfaceFlinger PID 309 started once, no recorded exit over 128.327 guest seconds to last kernel message. Allocator and composer each started once without recorded exits (131.007 and 130.761 s). Zygote PID 290 received SIGABRT (Jit thread pool, tid 396), later recursive ART SuspendAll timeout, init logged death at 125.526135. Two starts. SystemServer PID 457 after restart. Separate repeated audioserver SIGSEGV. Four identical 640x480 two-sampled-color RGB captures d2467d044dd69a10a8139f68a2d8582cf477dac670f8342171dc8bd2f9b2fede may be QEMU's inactive display. No confirmed Android UI, completed boot, game or physical ARM64 result.

Next capture the first ART fatal before recursive abort and correlate DRM connector modes, atomic commits and VirtIO SET_SCANOUT / RESOURCE_FLUSH with PPM changes. Check audio service dependencies separately. Keep lifecycle assertions intact.

## Interpreter experiment

[Vendor 3a27386](https://github.com/Ffenuss/ModKit/actions/runs/52667109222) SHA256 ae3bc58cca8d13b0ab16dc3ec2d0f7e2ab3a3608c0f83fe3a941640831ab1f7b. [Boot cbbc10a](https://github.com/Ffenuss/ModKit/actions/runs/52667497537) failed the lifecycle gate. [Logs](https://github.com/Ffenuss/ModKit/actions/runs/52667497537/artifacts/18205943579). Trace SHA256 88902afacbe8d4f98ffc56308112575c6457e3127c613b5e474a59146a477c23. x86-64 API35 emulator, AArch64 TCG Cortex-A57 one vCPU, arch_sys_counter, 971888/1048576 KiB initially available. AVB 1429 ms, init 3453 ms, second stage 11222 ms, observed 460150 ms, sampled QEMU peak RSS 1597196 KiB.

Previous 52665742244 at 02:54:40.707 ART tid 397 reported SuspendAll timeout waiting for runnable JIT worker 396 priority 1, barrier 1, then Aborting culprit thread. SIGABRT at 02:54:41.707 preceded recursive abort. [ART settings](https://source.android.com/docs/core/runtime/configure) dalvik.vm.usejit and dalvik.vm.usejitprofiles both read false over hvc0 in this diagnostic product. No SIGABRT observed. TCG scheduling latency is plausible but unproven. No evidence establishing OOM, clock drift or executable mapping denial as root cause. Full previous logcat unavailable, only CI excerpts preserved.

SurfaceFlinger one start, 363.286 s without logged exit. SystemServer PIDs 431/622/800 each missing android.hardware.health.IHealth/default at 255.193593/332.552156/410.366513 s. BatteryService.onStart failed in startCoreServices, system_server died, parent Zygote exited (four starts, three SIGKILL). PackageParsing observed, no confirmation of PackageManager/ActivityManager readiness or boot completion. Audio tombstone frame android::AudioFlinger::onFirstRef()+704 (b6a18e938bf112998a20398e46afa013), null SIGSEGV. VINTF lacks android.hardware.audio.core.IModule/default and android.hardware.audio.effect.IFactory/default. Verify actual audio implementation and symbolized call before attributing the dereference.

No verified DRM atomic/scanout trace. BootAnimation logged No animation file, shown 151036 ms, stop 152012 ms, between samples. All four QMP dumps matched the previous 640x480 hash. No proven guest frame or Surface presentation. Next integrate actual AIDL Health service and its VINTF, policy and hardware dependencies first. Sample around boot animation and verify QEMU trace backend before drawing display conclusions.

## Health AIDL V3

[Vendor 5af0324](https://github.com/Ffenuss/ModKit/actions/runs/52669464139) COMPATIBLE, CONFIG_POWER_SUPPLY=y. Unchanged [AOSP implementation](https://android.googlesource.com/platform/hardware/interfaces/+/refs/tags/android-15.0.0_r1/health/aidl/default/) from the reference SDK, standard hal_health_default and hal_health_service contexts. No battery overrides. SHA256:

    946821092542b4514c8198596480fd43ef29efc70a72b9e576730e7f6c8f1beb  android.hardware.health-service.example
    c1a8a66c52719cdce5d0d6d88b39b3e453e7f1133405371162c7b86031cb63cc  init rc
    25fe85c1947d8efa93b30c6dce65e830d92f87bb1035f0b837674f4f57873ae5  VINTF fragment
    8379c77d8e3dac20ae99ea2e7938bbc6e6f6b9dc3ecdd897dd717398b38c5eea  android.hardware.health-V3-ndk.so
    63bfafc826ff4b5902b958c8dbf435ceba0b19547bb31b6f2533290995dc5830  vendor.img

[First run](https://github.com/Ffenuss/ModKit/actions/runs/52669749924) Health PID 303, no battery, SystemServer 422 received update and completed BatteryService phase 200. Later termination, Zygote restart. [Second run 8fb2f1c](https://github.com/Ffenuss/ModKit/actions/runs/52671559079) passes lifecycle and health gates. [Logs](https://github.com/Ffenuss/ModKit/actions/runs/52671559079/artifacts/18209210382). Trace SHA256 b1491b484b5bb43bce9c3cfc039eed5794676200f4abe2099670ff73f2c1a098. 460024 ms observed, peak RSS 1656840 KiB, AVB 1513 ms, init 3544 ms, second stage 13042 ms. One start each for Zygote and SurfaceFlinger over 354.146 and 346.857 guest seconds respectively.

    I BatteryService: health: Waited 0ms and received the update.
    V SystemServerTiming: StartActivityManager took to complete: 7859ms
    D AudioSystem: getService: waiting for media.audio_policy

PID 424 resumed packagemanagermain watchdog and dexopt, then repeatedly waited for audio policy. Pre-watchdog warnings. AudioFlinger::onFirstRef()+704 crashes persist. Next integrate real Audio core/effect HALs and policy, verify media.audio_policy registration. No boot completion or confirmed scanout. Four samples identical to previous hash. All tests in x86-64 Android emulator with AArch64 TCG guest.
