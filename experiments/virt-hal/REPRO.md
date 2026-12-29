# Reproducibility checkpoint

No signing, boot or user APK. No change to the historic pins in avb-virt.sh and joint.json.

Historical ACK runs 52430846278 and 52467576505: same logged Ubuntu clang-18 1:18.1.3-1ubuntu1, runner image version 20261129.29.1, release 6.6.30-4k, Image size 36362752, config 7e9c26f6b493ce274ccd0444b86eb4efa9d114cd8a0b7bc1166638060f216c3f. board.sh sets host ci, user modkit, timestamp 2024-09-01 00:00:00 UTC. Image hashes differed:
854747a33f3eaa4c81b4a86e18f2c8bdf0b6f2d4c9942935fce55d4a3158a8a7
8bbbf9d6ae52b755c12f488f80c300e3b0ea22d3a896ca4e5713d0cb0b252163
Neither old binary nor original test signing identity available for binary diff. 52492841393 confirmed CONFIG_MODULE_SIG_KEY=certs/signing_key.pem, CONFIG_MODULE_SIG_ALL and SYSTEM_TRUSTED_KEYRING. Fresh Kbuild identities differ and the resulting public DER is embedded (byte assertion in both images). In 52493207261 holding DER constant but using A and B source roots yielded distinct certificate objects, build IDs and Images, first mismatch at 17207949. The absolute path is a reproducibility input. We cannot attribute each old byte difference to one cause.

[52497888145](https://github.com/Ffenuss/ModKit/actions/runs/52497888145) 47408a10b68035efcfa4507adaeaa2047f8142d4. Two independent extractions and compilations, same physical path sequentially, no object reuse, same ephemeral test key within one runner, fixed time, build version, LLVM 18 and config. [Metadata](https://github.com/Ffenuss/ModKit/actions/runs/52497888145/artifacts/18135329039).
eae197b24fe31a706c19d73bc04a002fd248106d3656e7b36f854a75804ff3f9  certs/signing_key.x509
eae197b24fe31a706c19d73bc04a002fd248106d3656e7b36f854a75804ff3f9  certs/signing_key.x509
2929426106a70d0c3c39553a8aade3e12ec36d992b6b3574f5fa987f1d012028  certs/system_certificates.o
f66f7f6b563458bce60692c0447f085e3c24f9880d2852089c2a64904f92bc5b  arch/arm64/boot/Image
    Build ID: 8f56888ef407574865f0359a9ac5138d956d5807
7401561d8084af55c7d577f22322cf2ce41c64e222170024fed821b7c8b89b63  certs/signing_key.x509
eae197b24fe31a706c19d73bc04a002fd248106d3656e7b36f854a75804ff3f9  certs/signing_key.x509
2929426106a70d0c3c39553a8aade3e12ec36d992b6b3574f5fa987f1d012028  certs/system_certificates.o
f66f7f6b563458bce60692c0447f085e3c24f9880d2852089c2a64904f92bc5b  arch/arm64/boot/Image
    Build ID: 8f56888ef407574865f0359a9ac5138d956d5807
different bytes 0 [] []
MATCH_KERNEL

Historical 52471000270 vs 52471883912: all common logged object SHA256s identical; allocator-v2.so and allocator-service changed. Previous sort missed the double-quoted find in the final executable command. Both now sort generated paths under LC_ALL=C. [52493207261](https://github.com/Ffenuss/ModKit/actions/runs/52493207261) graphics job passed, kernel job failed as above. Two independent compilations from pinned inputs in separate directories within one runner. Reverse-order control changes only link input ordering. [Metadata](https://github.com/Ffenuss/ModKit/actions/runs/52493207261/artifacts/18134180448).
4ec3670576554c2cb97dfa0522dc7d58776880b06f42313c72c20116419062b4  reversed
86a939c809c3bc4e3ee6705d4d89993ce547b8346a81d69b4dc7cd78d5fe19e8  allocator-service
a7778cba4966a676111b41245a4f889765c8ae1400a96a4e98944b6051a2360f  mapper.minigbm.so
4ec3670576554c2cb97dfa0522dc7d58776880b06f42313c72c20116419062b4  reversed
86a939c809c3bc4e3ee6705d4d89993ce547b8346a81d69b4dc7cd78d5fe19e8  allocator-service
a7778cba4966a676111b41245a4f889765c8ae1400a96a4e98944b6051a2360f  mapper.minigbm.so
MATCH_GRAPHICS

Repeat with [composer15] [repro] on the experimental branch. Reproducibility is scoped to identical inputs including the key. Random test keys are not retained. The existing 854747... kernel and bbd0f3... allocator expectations remain blocking. Recover historical trusted inputs or explicitly approve a distinct trust baseline before a new full AVB experiment. No private keys in artifacts. No ARM64 Android host or guest runtime result.

Final acceptance remains a single cold ARM64 Android-host run in an ordinary app, with host type, boot time, logs and frames, identical Waves APK SHA256, original hit leaving 20 HP, saved 150% profile leaving 15 HP, relaunch and return to original without reinstalling.
