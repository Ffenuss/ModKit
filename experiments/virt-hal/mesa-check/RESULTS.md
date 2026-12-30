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
