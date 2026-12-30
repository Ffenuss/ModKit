# Android 15 guest display checkpoint

Base b2f5200. Android 15 x86-64 emulator, test APK with QEMU TCG and signed AArch64 guest. No physical device. No delivered APK. Run IDs under https://github.com/Ffenuss/ModKit/actions/runs/.

* 52716143562 inspected Android 15 artd ShouldUseDex2Oat64. The ARM64-only guest had dex2oat64 but lacked the opt-in property (default false selects missing dex2oat32). frame-product sets dalvik.vm.dex2oat64.enabled=true. 52717444685 confirmed arm64-v8a, true, mesa and dex2oat64 in ART APEX. No code verification changes.
* 52717444685 SystemUI: failed to open /dev/dri/card0: Permission denied, EGL_NOT_INITIALIZED. 52720156283 verified Android Mesa swrast selects DRM_NODE_PRIMARY unless EGL_FORCE_RENDERNODE is defined. 52721867859 f6f404a built Mesa 24.1.7 with this switch. EGL SHA256 63cfe154cf686bfb9797ddb7b9acb48cc17b849677dc2d2b94c3401ca5bedcf8. No new device permissions. 52722534442 03c637f vendor COMPATIBLE, vendor.img SHA256 81ebbfe29cf62c7d48b72305466fa4a70849bf652741e3727b432eae7ded9348. Own direct-boot Activity only, no lock dismissal.
* 52722987700 35ccb86 failed lifecycle. Guest boot_completed at 536.969941 s. ActivityTaskManager START u0 result code=0. GuestFrame: create uid=10094 then GuestFrame: EGL init=true error=3000. No confirmed draw. 740127 ms host observation, 1680440 KiB sampled peak QEMU RSS. Zygote restarted once. Trace digest de74f361d3de2a9b0391d0839669780e75467fd0d2d5ad0b83a13d37a000c8e3.
* 52725840110 ddfc469 failed lifecycle. Trace digest fda321be6e20a1da38945e2185c6919ea86806047a6612bfdd0665796d5a4d12. AVB 1267 ms, first init 3098 ms, second 9574 ms, observation 1010156 ms, sampled peak RSS 1682356 KiB. SF one start zero exits over 923.87 s. Composer and allocator one start each. Zygote and audioserver three starts each, two exits each. Watchdog: Blocked in handler on main thread (main) for 73s. BufferQueueProducer [VRI[systemui]] allocateBuffers: failed to allocate buffer (0 x 0, format 1, usage 0x33), dequeueBuffer: createGraphicBuffer failed, HWUI: dequeueBuffer failed, error = -129. Also seen on FallbackHome and Wallpaper. Causality with watchdog not established.

Both boots: four PixelCopy comparisons exact after requesting RGBA_8888. Every QMP RGB digest identical d2467d044dd69a10a8139f68a2d8582cf477dac670f8342171dc8bd2f9b2fede at 640x480 versus Android display 720x1280. No valid Android scanout, no proven input. Keyboard enumerates but send-key requires draw=0. Keep the gates in frame-check/check.sh.

Next capture GraphicBufferAllocator, Gralloc5 and Binder transaction status around first failed allocation, compare nonzero RGBA buffer requests with CPU and GPU usage from Frame, then trace mapper import, KMS commit and scanout. Require successful two-colour draw and input before Waves. Keep AVB, FBE, SELinux and sandbox intact.

## Binder and KMS follow-up

52729720072 (8e72cc4): kernel time 217.834423 allocator PID 302 binder translate fd failed, transaction reply to 420:507 failed 1534/29201/-1 size 236-16. AVC 217.843211 bootanim -> hal_graphics_allocator_default_tmpfs:file read write denied permissive=0. The hex path decodes to a memfd named for bbq-adapter#0(BLAST Consumer)0 reserved region. The failure is in delivery of the metadata FD before mapper import, not evidence of invalid dimensions. Earlier GraphicBufferAllocator logs include 720x1280 layerCount 1 format 1 usage 0x933 and 1x1 format 1 usage 0x33, both -129.

52733448156 (a80dae7) vendor SHA256 eeda79eae4cb6f2f3ff20a637d0f213b4c6c899887685f7c40b1a1516753c0b0. Only the existing graphics allocator client role receives file getattr/read/write/map on allocator-private tmpfs via Binder. No path open, execute, new GPU grants, permissive domains or MLS exemptions.

52733904409 (71093b3) failed stability but demonstrated Android startup graphics. Guest kernel at 1008.440947 and 1008.513012 logged drm_atomic_nonblocking_commit on 0000:00:03.0. Host sample peak 1694996 KiB, 1010215 ms. SurfaceFlinger 930.777 s with no exit. Zygote SIGABRT at 269.469243 then SIGKILL at 782.292855. Raw trace digest 4df97d68b6751984de9481137529f037ffb13f19f9375156d4dd8e47b9d96e06. All four 720x1280 P6 RGB payloads had zero PixelCopy differences. In order:

    76d8b7cc70a0578a4d36ea562ccab810e49300cd99fbcb88edd94f3cb2fab50b
    dfcced79463c22e3b60559713efa19c7e9368fb40b3f51e1dd468f719124531d
    f14c7384aa5c6013143ed24eecd65235f32e452539fc86c9cc021d7744e5f085
    d1a9cc54b154ce945b3036aa198e5b587785b330c2cfbfe57e4fcb9d909b2d31

52737649392 / 52738128887 (3ffbe54) 360x640 mdpi, three distinct scans and four exact copies. SystemServer Watchdog main thread blocked for 72 s then 60 s. A later ART SuspendAll timeout named the Jit thread pool worker. Scaling alone does not resolve this.

52741824277 / 52742254553 (5ee9ddc), optional animation off. Vendor 00994570ee89575dc3d63cb40ed9a7ec6f957fbab90b2aad82d18ea078d09a22, Frame.apk d2fd3bb28538153e1585a819814213cb77417fddc1e221a714e09ba55d2c504c, trace 787bcec8db582530efb293b47c2e1d43265f99f81931f43dbf8607c7073e39f4. No useful UI. At 987.137988 allocator 304 translate fd failed. AVC 987.197502 platform_app:s0:c512,c768 -> hal_graphics_allocator_default_tmpfs:s0 file write denied permissive=0 for Wallpaper reserved region. Same for AHardwareBuffer PID 2013. Three zygote exits. No evidence that this caused all restarts.

Next verify category constraints against the Android 15 platform MLS policy and use a standard graphics shared-buffer backing for minigbm reserved metadata with matching allocator/mapper size, lifetime and CPU synchronization tests. Do not grant broad app access or exempt domains from MLS. Test the actual ordinary app client separately from platform_app. Keep watchdog and input gates. No successful Frame.draw + space + second draw, no Waves test, no physical ARM64.
