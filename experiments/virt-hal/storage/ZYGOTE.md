# Android 15 ARM64 guest — DRM and zygote checkpoint

Host: normal test APK, Android 15 x86-64 emulator. One AArch64 TCG vCPU, 1024 MiB guest. No ARM64 hardware test or guest display proof.

- 52607139726 matched SDK vendor ro.zygote=zygote64 and arm64-v8a ABI lists, checked both corresponding system init files. Earlier VM used -nodefaults with disk and RNG only. QEMU and ACK support virtio-gpu-pci and DRM KMS. Attach 720x1280 scanout, keep -display none.
- 52607555075 first real GPU run. At 51.322386 enforcing SELinux denied allocator read/write on renderD128 labelled device. Denied card0 too. PID 363 exited 1 at 61.857533 after both denials. This run only gated process start.
- 52609139118 (51a059d) matched the SDK gpu_device type for card0 and renderD128, applied it to /dev/dri and those exact nodes, copied SDK ueventd modes. No additional allow rule. Vendor SHA-256 9b513a92d89c9142efca81e258b92cc2807d88637607cc33987ca42901452181.
- 52609624152 (e3b1e8337d0328bc0fce1c5741e30f4190a396e9) passed the stricter allocator, encrypted storage, BPF, DRM and zygote-start gates. AVB 1576 ms, init 3186 ms, second stage 12561 ms, observation 210071 ms, sampled QEMU peak RSS 1266252 KiB. Artifact 18181662840, UART android.log SHA-256 8cf5f252dfaf06700b95dea1de76218e3fea3f98545b10ee7c9eef304cb09449. Audits 52611151042 and 52611266854.

Guest seconds:

    0.636910 one scanout, zero capsets, no virgl
    0.648278 Initialized virtio_gpu 0.1.0 0 for 0000:00:03.0 on minor 0
    101.317637 started service 'zygote' has pid 291
    103.684484 started service 'vendor.graphics.allocator' has pid 299
    103.989852 started service 'vendor.hwcomposer-3' has pid 300
    106.973350 started service 'surfaceflinger' has pid 308
    110.386190 PID 300 IComposer/default found in device VINTF
    110.480696 boringssl_self_test_apex64 exec_start succeeded
    128.368071 surfaceflinger received signal 6
    128.514971 surfaceflinger onrestart requested zygote restart
    128.539887 zygote received signal 9

One allocator start and one composer start, no recurring allocator exit. Eight starts each of SurfaceFlinger and zygote. UART contains no IAllocator/default, CANNOT LINK, Abort message, EGL_NOT_INITIALIZED or SystemServer marker. Process survival alone does not prove Binder registration or successful allocation. UART is not full Android logcat or HAL stderr. Next obtain an authorized guest crash/logd trace for SurfaceFlinger, verify actual EGL/GLES provider and mapper loading, then require a stable zygote and independent SystemServer marker. No fake secondary zygote for the 64-bit-only product.
