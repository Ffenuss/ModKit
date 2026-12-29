# Android 15 virt — full GPT diagnostic

[Vendor CI 52524665039](https://github.com/Ffenuss/ModKit/actions/runs/52524665039), f2e4e8a7da2b5cedfdd0de6026a21f3b58c67fe6, VENDOR_CHECK=0 SYSTEM_VENDOR=0. [Runtime 52529834450](https://github.com/Ffenuss/ModKit/actions/runs/52529834450), b3e3c07d8488e63e53992ebc32b94f5e25d4e8b8. [Logs only](https://github.com/Ffenuss/ModKit/actions/runs/52529834450/artifacts/18148509008), seven-day retention, SHA256 c4b18e86901b893c513bbd641e7dadad80ae901154be27aa65cd7fa9995907ea. Success criterion is second-stage entry. Guest subsequently halted.

Reproduce via firststage.yml inputs described in ../firststage, diskvendor.yml and fulldisk.yml. Cached binaries checked against run-specific SHA256. If caches expire, independently rebuild and enroll fresh inputs. No historic private key reused. Same licenses and SDK restrictions as ../firststage. AOSP SDK API 35 r02 read-only system images match CI 52503093857. Generic ramdisk from both SDK cpio archives excluding SDK lib/modules (virtio_blk built into ACK); original init compared byte-for-byte. No module signature exception. EROFS vendor built with policy and checkvintf against ACK config. No claim of runtime HAL completeness.

Single-slot GPT, logical 2756706304 bytes, initial allocated 1586593792 bytes. RSA4096 vbmeta covers 3 payload hash descriptors and 5 verity descriptors including unchanged SDK trees (SHA1 for system_ext/product/system_dlkm). GPT structure itself uses CRC. Writable metadata ext4 and blank private 1 GiB userdata are outside AVB. No automatic formatting added. Linux x86_64 runs disposable copies and rejects foreign key (5) and mutations of boot/init_boot/vendor_boot (3). App-private disk copied by CI via run-as with whole-file digest verification. Test APK is instrumented. No disk or APK published. Rollback floor 3, signed index 9, no commit authorization.

Linux host: second stage at guest 8.596880 s, peak sampled 497968 KiB. Android API 35 x86_64 emulator, AArch64 TCG, 1 vCPU 1024 MiB: wall clock from QEMU launch to AVB 1523 ms, initial init 3137 ms, second stage 11702 ms. Sampled RSS 568424 KiB, observation 95094 ms including halted time. No physical ARM64. Host preparation excluded.

Selected Android evidence:

    LIBAVB result=0 floor=3
    CHANNEL CLOSED floor=3 kernel=36362752 init=2363996 vendor=582
    [    1.146743][    T1] init: init first stage started!
    [    1.697949][    T1] init: [libfs_mgr] __mount(source=/dev/block/by-name/metadata,target=/metadata,type=ext4)=0: Success
    [    9.323078][    T1] init: Loading SELinux policy
    [    9.759087][    T1] init: init second stage started!
    [    1.802670][    T1] EXT4-fs (dm-0): mounted filesystem 5340bd7e-7716-5679-8c1f-b7aa5061da3a ro without journal. Quota mode: none.
    [    1.856966][    T1] EXT4-fs (dm-1): mounted filesystem 33a3f555-929a-5e9c-9be3-ebc749acc57a ro without journal. Quota mode: none.
    [    1.886328][    T1] EXT4-fs (dm-2): mounted filesystem f7a49730-f1d2-5a70-8d1d-758c30b51763 ro without journal. Quota mode: none.
    [    1.912901][    T1] erofs: (device dm-3): mounted with root inode @ nid 40.
    [    1.936632][    T1] erofs: (device dm-4): mounted with root inode @ nid 38.
    [   30.796875][  T149] DEBUG:     1: system/security/keystore2/src/globals.rs:342: Cannot connect to Keymint
    [   33.206673][  T165] DEBUG:     1: system/security/keystore2/src/globals.rs:342: Cannot connect to Keymint
    [   41.710302][  T127] vold: Failed to prepare /data/data: Read-only file system
    [   41.723127][  T215] vdc: Command: cryptfs init_user0 Failed: Status(-8, EX_SERVICE_SPECIFIC): '0: '
    [   41.737279][  T209] DEBUG:     1: system/security/keystore2/src/globals.rs:342: Cannot connect to Keymint
    [   44.904798][  T227] DEBUG:     1: system/security/keystore2/src/globals.rs:342: Cannot connect to Keymint
    [   50.426852][  T239] DEBUG:     1: system/security/keystore2/src/globals.rs:342: Cannot connect to Keymint
    [   51.579052][    T1] reboot: Restarting system with command 'netbpfload-missing'
    [   51.579781][    T1] Reboot failed -- System halted
    [    9.759087][    T1] init: init second stage started!

Next inspect netbpfload init service path and tethering APEX activation against Android 15 source. Independently supply genuine compatible KeyMint and secure dependencies, and implement clean encrypted userdata provisioning. No FBE success, stable Zygote, SystemServer or UI established. Do not skip mandatory services or downgrade checks.

Run hashes:

    GPT_READBACK boot.img fbf68a1842a8902f36d7874e6203f0c491821f50cf6d327f1f8ba2e837bc1d63
    GPT_READBACK init_boot.img cd766eeedd54405bd9de96bda5dd85c2d329604f1d82e559dfa4ad8956faec9e
    GPT_READBACK vendor_boot.img df851b78714c0ffd312cb9c2df6e31094d987d4d2eda47ab65bd157485016eaf
    GPT_READBACK vbmeta.img 4fadcadf325207a7ef77b780086031d137c03d73809ff95dfa7bded6a93e7268
    GPT_READBACK system.img 17d87f2b2e7262c8188e58cf5043996cf2d9ee578ce5ac49795116ef42479e75
    GPT_READBACK product.img 1a171f85d536f86557e314eec4f713d35732657954a5725ac423ad51328debec
    GPT_READBACK system_ext.img 2ebbdd505f879ff7c5e52c014f7028fc59c754dce6941bcc22aa9b417fb35f83
    GPT_READBACK system_dlkm.img edaf505a09c790152c93ee3468c7d8b4dd26fc9312ef69661c0eafc740b21fdd
    GPT_READBACK vendor.img 540e3589abcb29689970486a523019e26f338412380e4267441cb92b2bcb13cf
    GPT_READBACK metadata.img baaa131060acd3411e80aeeea15c05bd79c2334a01abe5f74dd7e9b0e7afc7b6
    11f5af968c6f25d947d68c45d15d8f3a376792d2d41e8407f03e1c08eebeab5d  assets/good.raw
    baa4ebf01be84e5c51f997e91a798d6737411c5aefcee2db3d240342a5f3cbbe  assets/rom.bin
    b7929282932966a07d03160e9a9848c754bb8e1a6baede4ffbd3cb7ee62610f4  root.bin
    1c3b1b00b7bf8e7c1a09be7f293182a70e479e7e5ac1fb4cbe87655da5654029  guest-init
    dbe044e36d4a1259a82beb17c9b8f5f0fc731364ace58f7b8f1ff4a48673b183  generic.lz4
    baa4ebf01be84e5c51f997e91a798d6737411c5aefcee2db3d240342a5f3cbbe  assets/rom.bin
