# BSP v1 firmware gate (blocked)

[Linux CI 52510574611](https://github.com/Ffenuss/ModKit/actions/runs/52510574611), cdc0aaf5267eeae0a6803eb7b1a4fe6c86fe07d0. Run firmware job with [composer15] [firmware] on experiment/virt-hal-75c9ddf. Ubuntu x86_64, QEMU 8.2.2 AArch64 virt, 1 GiB, Cortex-A57, read-only layout.py --plan. Serial observation bounded to 15 s. No Android host or kernel handoff.

[U-Boot v2025.01](https://github.com/u-boot/u-boot/tree/6d41f0a39d6423c8e57e92ebbe9f8c0333a63f72) GPL-2.0+ per upstream file notices. firmware.sh replaces only the compiled example root with the digest-pinned 1032-byte BSP-V1.md public AVB key from run 52503093857 and checks exactly one copy in the binary. Archive the public evidence locally under public-evidence before artifact expiry to reproduce offline key input. No private key. Observed SHA256 (build timestamps may vary)

    12421d279c948018ab9f076f4082171bc6404808f4b35fd6c2f02e22621dd2ca  u-boot.bin
    091cb889757d0932e18b7404408965ea4f406a58e2fb6c8ed2b744bdc26b1e86  .config

CMD_ABOOTIMG supplies address setters missing in run 52510282884. Linked avb_slot_verify, validate_vbmeta_public_key, optee_probe and both rollback callbacks with OPTEE_TA_AVB=y. Android boot method listed. Serial evidence

    => dm uclass tee
    uclass 121: tee

    => mmc list
    No MMC device available

Stop here. No TEE instance, secure firmware, AVB TA or provisioned replay-resistant backend. No RPMB device listed by QEMU device help. A writable file or restorable VM snapshot alone cannot anchor rollback. First require authenticated firmware and OP-TEE with AVB TA backed by trusted monotonic storage outside the restorable VM state. Test persistence across reset, rejection after snapshot restore and failure on backend loss. No such backend established for ordinary Android APK.

Independent blockers (source trace 52509818280 and build log)

* common/avb_verify.c:399 uses find_mmc_device even for a VirtIO disk. Need a supported block backend for this exact disk.
* boot/image-android.c:65 supports v4 parsing. boot/bootmeth_android.c:383 requests boot and vendor_boot only and uses slotted reads. Require verified init_boot and matching unslotted layout before handoff.
* Historical evidence retained public metadata only. Empty GPT has no signed payloads. Recover original images matching BSP v1 hashes or separately enroll a fresh identity during a new complete build. Never substitute fresh keys under v1.

Interactive development probe only. No firmware acceptance, mutation, foreign-key rejection, rollback enforcement or Android boot result. Require all before proceeding.
