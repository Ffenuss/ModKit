# BSP v1 — isolated trust experiment

[Offline run 52503093857](https://github.com/Ffenuss/ModKit/actions/runs/52503093857), 146f1c9f25531671928268d8c9e812471bde0540. [Evidence and public identities](https://github.com/Ffenuss/ModKit/actions/runs/52503093857/artifacts/18140450318). Reproduce via [composer15] [trust-v1] workflow. joint-v1.json applies to v1 only. See kernel-proof, proof and report/provenance.txt. Public avb.pem, avb.avbpubkey and module-cert.pem identify this run. No private signing keys retained. Independent clean builds share a runner and module identity. Subsequent runs create new identities and salts. No existing device trust or historic baseline update.

avbtool verified four signed footers and RSA4096 vbmeta containing eight partition descriptors. SDK system retains its embedded RSA2048 signature. SDK product, system_ext and system_dlkm retain unsigned SHA1 tree footers. Original bytes pinned by SDK digest, descriptors authenticated by new vbmeta. Not individually RSA4096 signed. Changing one byte at offset 4096 in a separate boot copy produced a digest mismatch. Original chain verified again.

```
MATCH_KERNEL
MATCH_GRAPHICS
1b707194a37c879570eeb1c0920ffc5c75f99bd4b124179779bfcbcabaf490a2  ../virt-ack/A/kernel_common-3883774301afca050e47c8c864fcdc74ee0116ea/arch/arm64/boot/Image
aa4d04cab28fe48b96165e3937fa3f16faf247286524c3141aef728401fee997  ../virt-ack/A/kernel_common-3883774301afca050e47c8c864fcdc74ee0116ea/certs/signing_key.x509
86a939c809c3bc4e3ee6705d4d89993ce547b8346a81d69b4dc7cd78d5fe19e8  A/allocator-service
a7778cba4966a676111b41245a4f889765c8ae1400a96a4e98944b6051a2360f  A/mapper.minigbm.so
1b707194a37c879570eeb1c0920ffc5c75f99bd4b124179779bfcbcabaf490a2  ../virt-ack/B/kernel_common-3883774301afca050e47c8c864fcdc74ee0116ea/arch/arm64/boot/Image
aa4d04cab28fe48b96165e3937fa3f16faf247286524c3141aef728401fee997  ../virt-ack/B/kernel_common-3883774301afca050e47c8c864fcdc74ee0116ea/certs/signing_key.x509
86a939c809c3bc4e3ee6705d4d89993ce547b8346a81d69b4dc7cd78d5fe19e8  B/allocator-service
a7778cba4966a676111b41245a4f889765c8ae1400a96a4e98944b6051a2360f  B/mapper.minigbm.so
VENDOR_CHECK=0 SYSTEM_VENDOR=0
f95583495e073dd9c90bab662991b0a9941c30c4b9a37c6fc8c8bcd0e00b0fe8  images/init_boot.img
c7dfd5301911bf005abf437489d52d068ffec562e1ae2c11fac3254519493528  images/vendor_boot.img
939e402b3266f675c887483bbed2d0556f7ddcf9ba085e4fe6466a75ea1e6e65  images/boot.img
37d4c552f2dc03733da0cf48c222bd9e748a0880d5317876e4cdf7b7f0877f34  images/vendor.img
6d5151ec98c270ad898ba7fa55a58877522a0f6a365493735cca35611380290c  images/boot.img
ba18228d40cdbf88fdd6e5a655f887f8034c0b9913495a1d5fd460d0f8dc54ab  images/init_boot.img
1a171f85d536f86557e314eec4f713d35732657954a5725ac423ad51328debec  images/product.img
17d87f2b2e7262c8188e58cf5043996cf2d9ee578ce5ac49795116ef42479e75  images/system.img
edaf505a09c790152c93ee3468c7d8b4dd26fc9312ef69661c0eafc740b21fdd  images/system_dlkm.img
2ebbdd505f879ff7c5e52c014f7028fc59c754dce6941bcc22aa9b417fb35f83  images/system_ext.img
55f7faa3e67d6b990a666e194511a1b6c8e0d64f2d15ea788e27bd983534d8d9  images/vbmeta.img
b064bc5983ff3a897865d145d79bc622bfb8c96bab124cd46d22b44dcff5530e  images/vendor.img
88919cfed37f43793ad9113706359b82458dce04f5d2d64fcecc1a543a66309d  images/vendor_boot.img
0bdffe69eef1cba0d5613bd51664857ffccf17939226172838cd156e4578e644  report/public/avb.avbpubkey
0fb21f5fb494139c381c761c389159732f3bc2ea8e3f52ddc9116966265958ad  report/public/avb.pem
6b9a8da9c866693d5c8e6eee8dcd4adbb977a14c7337a8c7338d98a226b7224b  report/public/module-cert.pem
sha256 digest of mutation/boot.img does not match digest in descriptor
```

[52509154677](https://github.com/Ffenuss/ModKit/actions/runs/52509154677), Linux hosted QEMU virt, upstream U-Boot v2025.01 (GPL-2.0+, see upstream Licenses), qemu_arm64_defconfig. Read-only empty 11-entry GPT preflight only. The --plan geometry uses a 64 KiB vbmeta reservation, distinct from generated v1. CONFIG_ANDROID_BOOT_IMAGE and CONFIG_BOOTMETH_ANDROID are unset and help avb is unknown. No Android handoff attempted. Next require boot v4, init_boot, vendor_boot, bootconfig, root key binding and authenticated persistent rollback state. Verify rejection before handoff. Do not use direct kernel boot or preset verified state. Actual images require a fresh full run. Metadata and FBE provisioning, EGL, namespaces and physical ARM64 remain untested.
