## ARM64 compile checkpoint 57bd8dac41c944dcb944bc65433d8b7508648909

CI 52452225183 and pinned replay [52452746712](https://github.com/Ffenuss/ModKit/actions/runs/52452746712) compiled both original Android 15 minigbm translation units with identical SHA256. Both jobs FAILED at final service link. Supersedes the earlier missing-header result below. Run bash aidl15.sh then bash allocator15.sh on a fresh Ubuntu 24.04 SDK runner. See [dependency files and undefined symbols](https://github.com/Ffenuss/ModKit/actions/runs/52452746712/artifacts/18116577123). Locks cover system/core graphics-base 1.0–1.2, libhardware, nativewindow, AIDL common support, HIDL inputs and gralloc types (AOSP Apache 2.0 with upstream per-file notices, minigbm BSD, libdrm permissive). No vendor binaries redistributed.

ARM64 relocatable ELF only:
```
6d82da13c2cabd6029431af67045833ea81dc13afc5564973fa06f229be14c21  Main.o
fed2279ecbf6feb1a1c7d2290be33a6a15edb2886dcfafb1d3d48cddc267dbe9  Allocator.o
```

lld reports duplicate hidl_enum_values specializations in both objects including mapper V4_0 Error and common PixelFormat. Next reproduce with android-15.0.0_r1 system/tools/hidl host generator instead of Ubuntu 10.0.0+r36-3.1, verify emitted definitions and repeat strict link. No multiple-definition override. The object imports independently require real cros_gralloc_driver, convertToCrosDescriptor and cros_gralloc_convert_handle implementations among others. The current command tests only the partial library set, not full Soong. Supply the actual minigbm driver, gralloc4 utils and remaining vendor library graph before validating DT_NEEDED. No runnable service, Android boot or physical test.

# Allocator V2 checkpoint

[CI 52451436489](https://github.com/Ffenuss/ModKit/actions/runs/52451436489), 97ae5c6ec5828b79d00282f94e5f747d46a94f6d. Overall failure. Final locks capture the discovered files from this run, with discovery removed. Reproduce on fresh Ubuntu 24.04 with SDK as in AIDL15.md via bash aidl15.sh then bash allocator15.sh. Use [aidl15] in the commit title for that job.

All platform paths use android-15.0.0_r1. aidl15.lock pins Binder, frozen graphics.allocator V2, graphics.common V5 and common V2, platform support, cros_gralloc and HIDL dependencies. extra.lock lists SHA256, platform project/include root and destination. Main.cpp and Allocator.h are pinned in sources.lock. AOSP platform Apache 2.0, minigbm Chromium BSD terms, libdrm permissive notices per header. Retain upstream notices. No binary redistribution.

SDK 35.0.0 generated VINTF-stable IAllocator version 2 with upstream hash 9499fec09c544e9de5be3c87125721600f8ade66. Generated Binder and parcel code linked for ARM64 API 35 with -z defs. Ubuntu hidl-gen 10.0.0+r36-3.1 is a pinned host tool, not Android 15 Soong. It generated C++ headers from Android 15 Mapper 4.0, common 1.0–1.2, IBase and manager 1.0. Mapper 4.0 is a build dependency distinct from native mapper 5.0. The existing allocator V2 declaration matches 202404 IAllocator/default range 1–2. No new device compatibility claim.

Both Main.cpp and Allocator.cpp stop at platform/system/graphics.h:27 missing graphics-base.h. Next obtain sibling system/core/libsystem/include/system graphics-base headers and their generated graphics-common C headers. Resolve platform libui, libcutils, libhidl, libdrm, libminigbm_gralloc, gralloc4 and vendor binder dependencies before service link. No runtime, vendor or boot test.

27641e19cc24230f7e33449a9c4da4b1c962b6fc6dbf7453648299b74e3a3884  hdr/aidl/android/hardware/graphics/allocator/BnAllocator.h
b253ba8bb33f81c1cab73b94c41534b652c04b150894cb19025451be9bb990e1  allocator-v2.so
PLATFORM_HEADER_STATUS=0
9a9bd3a8deff54ba38a0a27310a73a891bd53f528c6ce8c11d7d2d331908478a  hdr/android/hardware/graphics/mapper/4.0/IMapper.h
platform/system/graphics.h:27:10: fatal error: 'graphics-base.h' file not found
platform/system/graphics.h:27:10: fatal error: 'graphics-base.h' file not found
