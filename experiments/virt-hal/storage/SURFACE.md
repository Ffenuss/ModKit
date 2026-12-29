# Userdebug guest graphics checkpoint

Android 15 x86-64 emulator, ordinary APK, guest AArch64 TCG. No physical ARM64 or Android frame evidence. No interactive guest connection or guest adb. The private test VM uses a separate VirtIO console backed only by a QEMU file in the test APK cache. Standard userdebug console identity, fixed exec, stdin from /dev/null, no input socket. Reads crash/main/system logd buffers on zygote-start with ro.debuggable=1. Host outer instrumentation reads its own sandbox file via run-as. 16 MiB polling threshold, 210 s observation, independent 250 s watchdog. No raw logcat artifact or private keys published. Only filtered diagnostics and a digest survive. This is a crash buffer with native stack entries, not a pulled tombstone file. Keep the reader out of release images.

First attempt 52612563097 failed. Audit 52614280894 identified an unexported init.svc.logd property. Replaced that trigger with the standard init event, no policy grant. VINTF/SELinux vendor run 52614369957. No changes to AVB, encryption or BPF.

## Original failure

Boot 4d0357b1aff43c69d692234d47ca358d924980f7, run 52614845532 passed capture, not uptime. 419832 bytes SHA256 05cbe234d0cd2b0ded2b40dd9b5a299fc4d9661a355e05f88832c15da1c71a24.

    couldn't find an OpenGL ES implementation, make sure one of persist.graphics.egl, ro.hardware.egl and ro.board.platform is set
    #03 /system/lib64/libEGL.so android::Loader::open(android::egl_connection_t*)+2176
    #04 android::egl_init_drivers()+80
    #05 eglGetDisplay+24
    #06 SkiaGLRenderEngine::create +44

## System ANGLE selected

Run 52616476248, commit 6b8114f26c06be2e0271932dbbc7dde57a418de0. ro.hardware.egl=angle. Vendor d33854572e95a9cd15d176b77c10c69d30847fcd4d514dd5c55c3d16880660e2. Actual SDK system/lib64 SHA256:

    244fa6f8fb33081298df4bcf878d3fa33ce90c10d8fbff0c3f2f03a22c1a1411  libEGL_angle.so
    b95da08d0dc11ffc2cd56685a17a9cdd45ae7113b07e04b504693476eb72d693  libGLESv2_angle.so
    dd04872172f684692009ebef5213465354bd2f2fbdd4acab9ed58d4fdf48efc9  libGLESv1_CM_angle.so

Run 52616830459, commit 926655f6b2a33e80f93598ccd2f0463b736e0d4b failed the strengthened lifecycle gate. UART artifact 18186280810. Guest logcat 316638 bytes SHA256 5d4c4ecdf1a5e4fadb884b1bdeea6731fab9682cb44760b38115a6d90b6c623b. AVB 1141 ms, first init 2349 ms, second stage 9254 ms, observed 210034 ms, sampled QEMU RSS peak 1285192 KiB.

    SurfaceFlinger: Using HWComposer service: default
    RenderEngine: Threaded RenderEngine with SkiaGL Backend (Ganesh)
    ANGLE Display::initialize error 0: Internal Vulkan error (-3)
    RenderEngine: no suitable EGLConfig found, giving up (format: 1, vendor: Android, version: 1.4 Android META-EGL
    #03 pc 00000000004583f4 /system/bin/surfaceflinger android::renderengine::skia::SkiaGLRenderEngine::chooseEglConfig(void*, int, bool)+600
    #04 SkiaGLRenderEngine::create +688

Vulkan -3 is VK_ERROR_INITIALIZATION_FAILED. The loader now reaches ANGLE. Inventory 52612085467 found libvulkan.so in system and vulkan.ranchu.so in the reference SDK vendor, no packaged SwiftShader ICD. This custom vendor has no compatible Vulkan HAL. The current 2D virtio-gpu has zero 3D capsets. Copying Ranchu alone cannot supply its required host renderer. Do not infer an exact failing Vulkan call from the truncated ANGLE line.

Allocator and Composer3 each started once with zero observed exits over 130.70 and 130.41 guest seconds. No proof yet of end-to-end mapper import, native buffer presentation or KMS scanout. Zygote and SurfaceFlinger each started 14 times and exited 13 times. No SystemServer info marker. Also missing ro.sf.lcd_density. The gate requires at least 60 guest seconds per service with a single start, no exit, plus SystemServer evidence.

Next: build a matching guest AArch64 software Vulkan HAL from AOSP external/swiftshader 86756f910f829bd2347dae22b33fda5158db464a (see trust-v1.sh), verify license, Android HAL entrypoint, linker namespace and native buffer support, provide the virtual display density, then prove physical-device enumeration in Vulkan, EGLConfig, real allocation/import and present. No claim of a working backend until those tests.
