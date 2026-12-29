# First-stage Android handoff, 94c9851b993409e3571c53bb936a3112dbdd2354

[Inputs](https://github.com/Ffenuss/ModKit/actions/runs/52518977891) at 8566cd9ddc9773e580df822e4e7f8b54778f85c8. [Runtime](https://github.com/Ffenuss/ModKit/actions/runs/52523743569) and [logs only](https://github.com/Ffenuss/ModKit/actions/runs/52523743569/artifacts/18144144537), seven-day retention, ZIP SHA256 5c9f32b213645b19d9a8ed74977729d3983ac39e2dda3827c7d72d8c18f45b7d.

Run firststage.yml for the two inputs, then handoff.yml with exact cache IDs and independently checked digests. On expiry make a new run-specific enrollment. Fresh CI module certificates and test RSA roots change identities. No permanent credential or BSP v1 replacement. ACK 6.6.30 GPL-2.0, source and config in ../../virt-ack and inputs.sh. QEMU TCG 9.2 Android build in ../../qemu. U-Boot v2025.01 GPL-2.0+ and libavb BSD, adapter from ../avbgate. AOSP SDK API 35 ARM64 r02 ramdisk only (SDK terms apply, no redistribution), Android 15 r1 mkbootimg and avbtool. No SDK APK executed.

One read-only GPT with boot, init_boot, vendor_boot and vbmeta, one firmware used for Linux x86_64 and Android 15 x86_64 emulator hosting an instrumented APK. No direct kernel injection. Android ledger freshly provisioned at floor 3, signed index 9. No capability issuance or write after provisioning. Host consumes V, acknowledges with C before booti. EL1, 1 vCPU, 1024 MiB guest. GICv2 normal timer, UART0, RTC and PCI/MSI routing, secure UART1 remains Group 0. Linux negative runs: foreign root 5, each payload mutation 3, no handoff. Android ran positive image only. Logs in host order:

    good elapsed_s 4.815015370999959 peak_sample_kib 380172
    CHANNEL CLOSED floor=3 kernel=36362752 init=2080137 vendor=588
    [    0.772497][    T1] init: init first stage started!
    INSTRUMENTATION_RESULT: proof=FIRST_STAGE floor=3 avb_ms=1129 init_ms=2337
    sampled QEMU peak RSS KiB 369240
    CHANNEL CLOSED floor=3 kernel=36362752 init=2080137 vendor=588
    [    0.829367][    T1] init: init first stage started!
    INSTRUMENTATION_RESULT: proof=FIRST_STAGE floor=3 avb_ms=1129 init_ms=2337

Android elapsed from process launch through first host observation, excluding asset copy and installation. Sampled QEMU RSS only. Linux elapsed includes 3 seconds after marker. No physical ARM64 test.

Stop before system mount. SDK attempts duplicate virtio_blk.ko, signature warning and module already loaded, insmod fails. Use a dedicated first-stage ramdisk with built-in ACK VirtIO, sign any necessary modules under the matching test identity. No relaxed signature policy. First-stage waits for metadata, product, system, system_dlkm, system_ext and vendor. Next supply these with the real full vbmeta chain and isolated writable metadata/userdata. No claim of system verification, enforcing second stage, FBE, framework, UI or gameplay. Do not advance rollback indices on this milestone.

SHA256

    3862e62370033f16c2877f6e2105677838900aecff825e095b14be51c4f60c7f  Image
    37d84b3d162e0bc62e36c1f4e1c63c85ea0caa9f29be023eb2f8efe006ad948c  mkbootimg.py
    6ee0b2e3c3323ae8fccf326bf9a526451eac977005efabf7d129b3063bcfb945  gki/generate_gki_certificate.py
    2f75810380947846cd625d386e9f27d41fc1c5a42f87a9f909b4355a39f09c7a  assets/good.raw
    c370a093254c3bd88c12a11797a651f65277900b4e2a6dec18bc69cbc15bde06  assets/rom.bin
    d66582a55d96a4d55ae6ff43d36274acfb13c7930f4d62a418035c4e1b6a80c8  root.bin
    1c3b1b00b7bf8e7c1a09be7f293182a70e479e7e5ac1fb4cbe87655da5654029  guest-init
    fbf68a1842a8902f36d7874e6203f0c491821f50cf6d327f1f8ba2e837bc1d63  boot.img
    f95583495e073dd9c90bab662991b0a9941c30c4b9a37c6fc8c8bcd0e00b0fe8  init_boot.img
    4fc822b7d5367835bbfa7115fe0b6bed44e2630b3f0612645d2069f415462235  ramdisk.img
    dbd6a6627e526b540965791448224d44ff752d1ea3e8ef813c76992fdb0ef662  vendor_boot.img
    af22824ccf5257c244a8b8541736288ea5fd4c9ea1cb3828a454938ea3f832a1  lib/x86_64/libvirtprobe.so
