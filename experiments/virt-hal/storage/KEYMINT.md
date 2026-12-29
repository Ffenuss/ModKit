# KeyMint and tethering recovery after f1cd66b

Ordinary test APK on Android 15 x86-64 emulator, QEMU TCG AArch64 guest, fresh test data only. See README.md for previous failure. No phone, production secrets, hardware-backed key or production patch compliance claim.

- Vendor 52602714007 and boot 52603257286 with aligned board/API metadata still failed. Init started PID 128 at 21.658493 and still saw it running at 25.279535. Keystore2 failed on binder::get_interface at globals.rs:226. The optional diagnostic stderr sink was denied by SELinux. Removed that option, no policy grant.
- Source audit 52604698054, android-15.0.0_r1. hardware/interfaces/security/keymint/aidl/default/service.cpp constructs the SOFTWARE device before registering it. system/keymaster/android_keymaster/keymaster_configuration.cpp lines 44,65,166 wait for ro.vendor.build.security_patch. Our minimal build.prop omitted it. The service declaration alone could not fix this. This diagnosis follows source and a controlled boot comparison, not a captured thread stack.
- Vendor 554bddcc657fd5c52521c1b6990a684d0201394c, run 52604813107. install.py requires a unique matching SDK vendor property from both extractions (2024-09-05). SHA-256 fc861da60e30b4a73a1d06838def09dc0caed4e9428c6be7232d5292a21c72be before AVB packaging. Keep this metadata paired with the pinned inputs. The reference PureSoft implementation is for this isolated test device only. It provides no TEE separation from a compromised guest. A hardware-backed deployment would require a separate secure implementation and provisioning.
- ELF64 AArch64 /system/bin/linker64. Direct DT_NEEDED (all .so) android.hardware.security.{keymint-V3,rkp-V3,sharedsecret-V1,secureclock-V1}-ndk, libbase, libbinder_ndk, libcppbor, libcrypto, libkeymaster_portable, libkeymint, liblog, libpuresoftkeymasterdevice, libutils, libc++, libc, libm, libdl. Service context hal_keymint_service, process hal_keymint_default.
- Boot fa1c4a6dedc0e30c50e02fd2dff0bf407b4bb84f run 52605310213, artifact 18181760793 (temporary). Audit 52606754866 checked the same android.log SHA-256 c29bca8c42608b888ca10b081907cd31e6140f4a0e52892ff4d449ac45a90068. Host AVB 1489 ms, init 3106 ms, second stage 11683 ms, observation 140134 ms, sampled QEMU peak RSS 1220868 KiB. Guest timestamps follow.

    22.793727 PID 129 hal_keymint_default -> IKeyMintDevice/default found in device VINTF
    22.819914 ISecureClock/default, 22.839907 ISharedSecret/default, 22.855910 IRemotelyProvisionedComponent/default
    26.317798 /system/bin/vdc cryptfs encryptFstab /dev/block/by-name/userdata /data true ext4 false
    30.624110 EXT4-fs (dm-38) mounted r/w with ordered data mode, journalled quota
    32.275021 fscrypt: AES-256-XTS using implementation "xts-aes-ce"
    56.067476 Successfully mounted package /data/apex/decompressed/com.android.tethering@352090000.decompressed.apex
    62.090843 cryptfs init_user0 exited with status 0
    96.609123 NetBpfLoad: success.

    96.615580 Service 'bpfloader' (pid 291) exited with status 0

Log hash and fscrypt audit 52606867018. No SystemServer or Android UI evidence. At 11.084081 and 11.108305 init.rc cannot expand ro.zygote for the zygote and boringssl imports. Match the SDK ABI and installed rc pair before restoring the property. At 102.361146 vendor.graphics.allocator PID 302 exits 1, triggering SurfaceFlinger restart. Check the actual GPU device, DRM nodes, init and linker logs before attributing a cause. These gates are independent of the storage pass.
