# Secure boot experiment — tiny signed self-test

Separate ephemeral identity per job, unrelated to BSP v1. See .github/workflows/avbgate.yml. Reproduce by running build.sh on clean Ubuntu 24.04, V4=1 for container-only mode. Never use these debug APKs for distribution. U-Boot v2025.01 (GPL-2.0+, upstream license notices), built-in libavb (BSD), AOSP android-15.0.0_r1 avbtool and mkbootimg (Apache-2.0), QEMU 9.2.0 Android port from ../../qemu (GPLv2, component licenses apply). Source hashes in scripts and ../../qemu/sources. Private keys are generated inside the runner, never uploaded. Determinism demonstrated only by rebuilding good.raw twice under one key. Reruns intentionally change identities.

U-Boot enters gate.c before interactive boot commands, never returns to a shell and has no unlock operation. Pinned ROM, single CPU, secure PL011, immutable VirtIO GPT input. Only slot 0 supported. The read-only AvbOps adapter uses the VirtIO block device, GUIDs from GPT, exact embedded root and the floor supplied on the secure channel. No verification-error allowance. No green state or TA response synthesized. In the small mode libavb must load exactly one verified 4096-byte boot partition at index 9 with a lower stored floor. Additional exact-byte allowlist limits EL3 execution to the two self-built multiply-and-return routines. The only successful test boot is execution returning 91 for input 13. The equally signed failing routine returns 78. Only success can request a one-shot capability for 0→9 (location 0, value 9). This is not the Android successful-slot protocol. No arbitrary image ever runs as secure firmware. See ../index/CHANNEL.md for trust assumptions.

[Linux CI 52513808304](https://github.com/Ffenuss/ModKit/actions/runs/52513808304) tested firmware with floor 3, no write acknowledgement. [CI 52514116710](https://github.com/Ffenuss/ModKit/actions/runs/52514116710) at 460ee3624bbb26447681fb3cff3da801691e84e9 tested the same job's signed images and firmware first on Linux then inside Android API 35 x86_64 emulator, QEMU AArch64 TCG and actual Android Keystore ledger. Results 3 = changed payload, 5 = foreign root, 4 = signed index 2 below 3. Failed routine left 3. Successful routine advanced to 9. After force-stop an independently signed index 8 (same root) was refused at 9. Synthetic disk restore and host-record tamper checks retained.

    gate=BAD3_WRONG5_OLD4_FAIL78_PASS91_COMMIT9
    cold=PRIOR_8_REJECTED_AT_9
    3e75e901130a66c2abffc88f4d5c97dc5c5812347cbed046aea9f172d5736e78  root.bin
    ceb254afbc72f3a2aa8d54018bc9ca1ad7a5e14686eb1a7b193c3b46b30d1a67  assets/bad.raw
    eabf10a8dbdb801468b9dac3928e6bace9b7b64eb8da8b72ee1eec91e3ba9889  assets/failed.raw
    7089d09e6a15f1934f8d9b0c0758f6ce0d18c5c066b8f0f098fafffaffd52e91  assets/good.raw
    c0cc39813c7c14f65d192f287cf0e13c931d9544bf862a4d7c03586b9091ce29  assets/old.raw
    09a50206ef4b60b45fe83941a2c14f502a0575fdad4c9a750912cee3699b43a6  assets/prior.raw
    7089d09e6a15f1934f8d9b0c0758f6ce0d18c5c066b8f0f098fafffaffd52e91  assets/repeat.raw
    d9821296bc2a7aabe8995a25e5fd35db6dcb802adb9409ae308d787981c2ebfd  assets/rom.bin
    26c1de4266cc1e16486811a4ebeeb39462e811f7dc473552c79f383d3d5de88c  assets/wrong.raw
    4f96cb6858492a64b32f5e12fc42d6233333df814fd575949178542ac29e5c5c  lib/x86_64/libvirtprobe.so

## V4 verification only

[CI 52518430476](https://github.com/Ffenuss/ModKit/actions/runs/52518430476) at 2ade6b330ea4d82d2f3c76bb5857a550c1ff2a0c. Use [v4-only] in this branch's push message. Linux x86_64 host QEMU virt AArch64. Real mkbootimg v4 containers with diagnostic payload, small marker cpio and QEMU device tree. No Linux kernel or Android init. Separate fresh key. 12 MiB GPT disk with 2 MiB partitions and backup GPT space. Each single mutation in order boot, init_boot, vendor_boot was refused. No commit path in this mode.

    6b77acf488cbb2ea5cb9ea6d91c9a03f5e7e7553b17b1317e42c8023d6b7c1cd  assets/good.raw
    69c178a350e28514c71e91c485949418609f73358a42b463d53ace6ac9e8c2cd  assets/m1.raw
    7b99434d51a021aeb718fe571f20292db215702d74dc0f2a7dbc6ea43d2fea79  assets/m2.raw
    77e6bdc1b2bb4a7a2bc741c34803d92799201b4727a68c887356402785e4ea16  assets/m3.raw
    f8781df64d430d2d70b1226905c33176886c13c0eed93fc18cb1466f2a78db63  assets/rom.bin
    e74448c2590a62cb640039336b086c709db6540eb6d8d233f9edcd8ad671602a  root.bin
    m1 b'3'
    LIBAVB result=3 floor=3
    m2 b'3'
    LIBAVB result=3 floor=3
    m3 b'3'
    LIBAVB result=3 floor=3
    good b'V'
    LIBAVB result=0 floor=3
    V4 boot verified size=8192
    V4 init_boot verified size=8192
    V4 vendor_boot verified size=1056768

Next test verified v4 buffers with a real kernel and ramdisks in nonsecure EL1, using a protected monitor for phase closure. Never execute an OS in this EL3 diagnostic harness. Need full vbmeta partition coverage, bootconfig and authenticated success policy before advancing production indices. Neither OP-TEE, hardware rollback, physical ARM64 nor guest Android boot was established. No BSP v1 identity changed.
