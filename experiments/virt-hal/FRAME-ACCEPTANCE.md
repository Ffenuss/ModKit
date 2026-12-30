# No-WLAN guest acceptance, Android 15

Frame gate passed at b3a0b58b8de3db61d4e115604ce487ce27032076, run 52794366556, artifact 18259264690. This is Android 15 x86-64 emulator -> ordinary instrumented host APK -> QEMU TCG AArch64 Android. No physical ARM64 claim.

Runs 52777467107 / 52777752363 / 52777868017: the stock SDK product declares WLAN on its original vendor, the virt BSP does not. Android 15 Goldfish bf456f45b33733b943cbd32bc8f8967240232963 EmulatorProvisonLib calls WifiManager.setWifiEnabled unconditionally. The no-WLAN product adapts Apache-2.0 provisioning source at build time. Keeps provisionRequired, pre/post, setup status bar and component lifecycle, checks both feature and actual service absence and requires display/keyboard setup writes to succeed before completion. No ADB enablement, verification changes, lock removal, mock modem or location opt-in. No shell writes to provisioning flags. Uses only public AOSP emulator test signing identity matching this SDK in ephemeral CI, not production trust. No APK distributed. The original downloaded system_ext partition hash stays 2ebbdd505f879ff7c5e52c014f7028fc59c754dce6941bcc22aa9b417fb35f83. New working copy preserves inode mode and context, passes fsck and gets new SHA256_RSA4096 AVB descriptor with FEC in the tested chain. OTA tools and stage test 52778592260.

52779429463 exposed SystemUI process startup ANR. 52783948201 verified documented Build.HW_TIMEOUT_MULTIPLIER consumers. This diagnostic TCG configuration explicitly sets ro.hw_timeout_multiplier=5; timeouts remain active. 52784692940 showed focus and BGR on this board. The display adapter retains raw QMP and PixelCopy and separately decodes the BGR channel order for the two Activity frames. The test checks every decoded byte independently and the fixed foreground/background colours. 52789908089 identified console carriage returns, now logged.

Run 52794366556: AVB 1209 ms, init 2826 ms, second 9063 ms. Guest boot_completed at 445.718609 guest s. Host observation 1130114 ms, sampled peak 2138868 KiB. One start zero exits for Zygote and SF across 525.225 and 519.369 guest seconds to last kernel record. BOARD_USER_1, BOARD_DEVICE_1. Frame focus 16:56:19.395. Instrumented host Surface tap -> VirtIO Space down at guest 16:56:25.846 -> input=1 .851 -> draw=1 .922 -> up .942. This is one mapped control, not generic touch forwarding. Both raw and normalized PixelCopy mismatch counts zero. Later SystemUI and phone ANRs (KeyguardService and safety refresh), focus lost at 16:56:33.630. Not sustained full OS stability.

SHA-256:

    1e194925408a4dd2525b343b31dbefe3eedb969e5202f207d8d7cfa5ba9c9cb8  board/system_ext.img
    a906f6b3abcd624256fd7a8caa956caa72fac49b38c8b3aea811cc7f1d712ba1  SdkSetup.apk
    70fd12a595e3f7a9c6053eb5cd1d73c18e976e3fa4e94a27cec161762fb57394  Frame.apk
    0ae235ddb54375de93faf96aced3937926225165e25ae16865266bdd00b78e84  vendor.img
    2c03d461fa1c8a020d7cc259f7fec29d5431a5434d4dce406caa155db0c360ed  trace
    2b6332b2c6ef5adc8f416ea9f48d2d77661c94a94320918f965b85eed9c3c999  visible2.rgb
    9474ee95d5fa3e0979c97131410f1a0f1060200e72a0ed3fe5435cd6ff3faf0b  visible3.rgb
