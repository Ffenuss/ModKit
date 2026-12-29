## Joint graphics vendor staging, NOT bootable

[52461288810](https://github.com/Ffenuss/ModKit/actions/runs/52461288810) 675931a03c2c3c12f24f92f51c20eebbcc7455d9 **failure**. [Reports](https://github.com/Ffenuss/ModKit/actions/runs/52461288810/artifacts/18119043120) tree.txt (modes, sizes, paths), vendor.sha256.txt, needed.txt, apex-deps.txt, compat.txt, vendor-only.txt, labels.txt, software.txt, blockers.txt. Run composer.sh then vendor.sh as in the composer job on a disposable Ubuntu runner. No SDK image redistribution.

A single target/vendor tree, 11 MiB rounded du, 30 AArch64 ELFs (three graphics modules plus 27 reference vendor library dependencies), two unchanged upstream init scripts with checked service paths, three pinned upstream fragments, device manifest target 202404 and graphics-only device-matrix.xml requiring system SDK 35. No original Ranchu vendor manifest, policy or APEX supplied to checkvintf. joint.json records the reproducible pins from 52460640010 confirmed in 52461288810 after sorting link inputs. Previous individual binary hashes in graphics15.json are historical. Hash variation was observed before ordering, exact cause not isolated.

Actual SDK 35 system, system_ext, product, system_dlkm, empty ODM, official apexd_host with target vendor. Device-only check 0, system/vendor check 65: Sepolicy version 0 doesn't satisify the requirements. No compiled device policy exists. No guessed version, kernel check or boot. Public AOSP system/sepolicy ad1c4255c49d57fe885894a8b690c0dfd542100b default vendor paths do not cover these two names. bsp/sepolicy/file_contexts proposes mappings to existing domains, uncompiled and deliberately outside staged vendor. Next generate platform-matched CIL, vendor contexts and mapping with Soong, check neverallows and secilc, derive VINTF sepolicy version from that build. Extend device matrix for full BSP. Rerun with pinned 6.6.30 kernel config before signing.

Bionic providers found under runtime APEX. File presence does not prove namespace accessibility. Need actual linkerconfig generation, vendor public-library resolution and mapper SP-HAL loading. Android 15 SwiftShader 86756f910f829bd2347dae22b33fda5158db464a src/Android.bp exposes vulkan.pastel. System ANGLE DSOs present. No software Vulkan ICD built/selected, no EGL context, no proof of native buffer interoperability. Need a compatible open software implementation and verified scanout. No vendor fstab, signed chain, Android processes, DMA-BUF or frame. Do not sign this tree. The diagnostic gate explicitly remains red pending runtime namespace validation.

## DRM Composer3 V3 strict AArch64 link

[52459614665](https://github.com/Ffenuss/ModKit/actions/runs/52459614665) a845dc351468e5ca5b25e441267c2fb8a3089b6d, composer job only. [ELF, dynamic symbols, library hashes and metadata paths](https://github.com/Ffenuss/ModKit/actions/runs/52459614665/artifacts/18119720698). Run bash composer.sh on a fresh Ubuntu 24.04 SDK runner with apt access. Use [composer15] commit marker on experiment/virt-hal-75c9ddf. Rebuild allocator and mapper separately as below. graphics15.json records expected installation paths, upstream rc/XML digests, binary SHA256 from the respective runs and direct dependencies. Mapper is loaded in-process. No init service for mapper. These inputs are not a merged vendor manifest.

DRM hardware composer Apache 2.0 (NOTICE), Android 15 r1 platform headers Apache 2.0, libdrm permissive, toolchain notices as below. DRM revision pinned separately to match V3. composer.lock pins header trees. Official frozen IComposer V3 d24fcd9648b8b2e7287f9238eee9180244612c10, graphics.common V5, common V2, allocator V2. 34 upstream units plus AOSP NativeHandle, platform-style -fno-rtti to match Binder and composer resources, -z defs --no-allow-shlib-undefined. Actual reference DSOs from SDK 35. No runtime loader or API transaction test.

Static integration only. Composer uses libui GraphicBufferMapper and getPixelFormatModifier, driver and mapper propagate modifiers. Upstream includes legacy Libdrm fallback. That fallback is not evidence of minigbm handle compatibility. Require actual metadata path selection, real VirtIO DRM PRIME import, compatible KMS plane and framebuffer modifiers, fences and scanout on a signed enforcing guest. No DMA-BUF pass, Android boot, frame or physical test. Next gate is a matching vendor linker namespace, SELinux policy, VINTF and software EGL/client composition.

## Mapper 5.0 cross-link gate

[52458208619](https://github.com/Ffenuss/ModKit/actions/runs/52458208619) eee7339eddd831bc7b2a9c3229e2a82c5c997168. [Text reports](https://github.com/Ffenuss/ModKit/actions/runs/52458208619/artifacts/18118607583). Same build steps and ABI caveats as below. The hal job sources mapper15.sh. Both binaries reproduced the SHA256 from 52457753213. Mapper.cpp from the pinned minigbm checkout (Chromium BSD terms), C++20, AOSP stable-C API and provider utilities from hardware/interfaces 488942f82bd1bc9ad1cb65a02c71421dc3a6a3d6 and libbase unique_fd.h (Android 15 r1, Apache 2.0). audit.py checks the ELF data object value 5, exact two defined exports, AArch64 DSO and absence of __ndk1/mock imports. Strict link with the same core objects as allocator. 189 dynamic imports. Upstream non-standard-layout offsetof warning in cros_gralloc_helpers.h:52 remains.

Static path only. Allocator.cpp calls convertToCrosDescriptor. Gralloc4 conversion and virtgpu_cross_domain.c list DRM_FORMAT_ABGR8888. Driver lines 314 and 398 pass the buffer modifier through the handle. Mapper.cpp:343 reports get_format_modifier(). See service-formats.txt. No negotiation or scanout claimed. Runner DRM card0 = simple-framebuffer, unprivileged heap open denied (heap.c skipped). No hardware access changes. No Android execution. Next test inside a signed, enforcing guest with virtio_gpu render node and real allocator registration. Allocate RGBA8888 CPU read/write, import duplicated handle via AIMapper, query actual fourcc/modifier/stride, lock/write/unlock with fences, reimport/read, free both and check fd counts.

```
670ee4419c5f8768121fc8dbcffa88b861e05a5a6e5adfb96dec0746e8c5db84  unique_fd.h
7dae5512a12e8c2faca41cc0acab3780489d44637e3db1479ab432230c30465b  allocator-service
87b84cf1cddffc2cce9405818a4dc4c8c37d0d0aee1a4d663ab376066b7f611d  Mapper.o
0546e2eba894b724912be7b92f1ca16a3bc94be416b52b64cafec8bbd641b2e2  mapper.minigbm.so
 0x0000000000000001 (NEEDED)             Shared library: [liblog.so]
 0x0000000000000001 (NEEDED)             Shared library: [libdrm.so]
 0x0000000000000001 (NEEDED)             Shared library: [libbase.so]
 0x0000000000000001 (NEEDED)             Shared library: [libbinder_ndk.so]
 0x0000000000000001 (NEEDED)             Shared library: [libcutils.so]
 0x0000000000000001 (NEEDED)             Shared library: [libgralloctypes.so]
 0x0000000000000001 (NEEDED)             Shared library: [libhidlbase.so]
 0x0000000000000001 (NEEDED)             Shared library: [libsync.so]
 0x0000000000000001 (NEEDED)             Shared library: [libc++.so]
 0x0000000000000001 (NEEDED)             Shared library: [libm.so]
 0x0000000000000001 (NEEDED)             Shared library: [libdl.so]
 0x0000000000000001 (NEEDED)             Shared library: [libc.so]
 0x000000000000000e (SONAME)             Library soname: [mapper.minigbm.so]
   190: 000000000003ef4c   112 FUNC    GLOBAL DEFAULT   13 AIMapper_loadIMapper
   191: 000000000009ece0     4 OBJECT  GLOBAL DEFAULT   22 ANDROID_HAL_MAPPER_VERSION
```

## Strict AArch64 allocator service link

[52457156343](https://github.com/Ffenuss/ModKit/actions/runs/52457156343), e3ee297c22437f572224eaf3b2a1132a4bd7fbe0, hal success. [Text reports only](https://github.com/Ffenuss/ModKit/actions/runs/52457156343/artifacts/18117163444). Reference job skipped. Supersedes previous link failures below.

Reproduce with hal in .github/workflows/virt-hal.yml using [aidl15] in the commit title. Clean Ubuntu 24.04 SDK runner, erofs-utils, bash host15.sh, bash aidl15.sh, bash archives.sh, bash reference.sh, bash allocator15.sh. Source pins in host15.sh, driver.lock, sources.lock, aidl15.lock and extra.lock. AOSP Android 15 r1 prebuilts/build-tools hidl-gen replaces Ubuntu generator. Enum collisions resolved without relaxing lld. Minigbm 4af8e07acaa379aea2c32e1d02ae709642056efe disposable clone omits only backend_mock registration. No mock source linked. Real VirtIO, driver, Gralloc4 utilities, NativeHandle and generated allocator linked with -z defs and --no-allow-shlib-undefined. AOSP HIDL and support Apache-2.0, minigbm Chromium BSD, libdrm permissive, LLVM libc++ Apache-2.0 with LLVM exception. Retain upstream notices. No SDK libraries redistributed.

Cross-link only. To match std::__1, NDK r27 C++ headers use Clang r522817 default __config_site resolved via its x86_64 Linux symlink. Target remains AArch64. Not a vendor Soong configuration or proof of ABI layout. System and vendor reference DSOs from sdk_phone64_arm64 include platform liblog for versioned symbols. Dynamic imports expected. No signed vendor, linker namespace, SELinux integration, registration or allocation tested. Next validate with target Soong libc++ and vendor variants, build mapper.minigbm and check dma-buf interoperability on the authorized guest.

```
dbf10d96b476657061e5d3e10920becd9edfda858bcf101dccfeca092cbce84d  hostlib/libc++.so
fe008a0ecae6b6753802a9fd321a1c3a3841e260e6b662e5db85e47929fbbe89  AllocationResult.o
68c2e0050fcca2dcfe617540334f48e3714642c298c6a75bf79f8107d53b579f  BufferDescriptorInfo.o
e5891330975f59f216c63da574bc7fd84b8243e1193af8b0e4e1801118eba502  liballocator_parcels.so
34b10102c5c333f648e6655009899e7690901992fda227afc065fd6db399fe2d  allocator-v2.so
52d51bdbdc32795f616dc3187954f176a29e77a0914c1e247d2aa9906fd3725a  hdr/android/hardware/graphics/mapper/4.0/IMapper.h
66efb9d49e93277ad038c7d1316505bdf61f7edb5368d550bbde747b30c6e352  Main.o
47374eb3ea347731de512bf1303041b2e6f5181f07d54e071837bf29dcaea61d  Allocator.o
92a68825b1d98ff20ccd1d952299f1a34e5bc6e09a42526293f1a9c30274975c  combined.o
574b2f7b2ae2473413de39836fb2485c2f489ee81553b817b337fd94d7630fbc  CrosGralloc4Utils.o
1a17be82f72c0f8561c8c21a765a9bd28f8770f7f3a2afbb4fb845d96b91c580  NativeHandle.o
ce5251448927adf503b5690090dd6a13896583707a5cc753ab871672d6b33275  cros_gralloc_buffer.o
ab25e7e461b9c811f472872927398b2de1337e00ea73c4f0b7fdc5e7eb85b1a5  cros_gralloc_driver.o
16e04b8e4d6794a6c9bc7b2cae9c55dbd68e77351931648f4badb480f2155299  cros_gralloc_helpers.o
7d20b39791b268369819cbee64a01d63aee8712cb794c3cbc838cb0f157a6cc3  drv.o
59d9d3766e669944496110489b2b516341fc343cbad0ef0467b645bdfed7bf0f  drv_array_helpers.o
96f59e7642b52c8b0c36065c9b1725e8e1478e5b3344d39605fe0397d53ca11f  drv_helpers.o
2c41f3bc454583c53ea3d91cd26ad080663158c687c1175159f84148f3b9070c  dumb_driver.o
0f843e033624fca46489d28887aeea2cb83257f27651faa9e478d6c7c3a472e4  virtgpu.o
08f97a26d9d8a49b457aa170c1d282064da872e7c860db0c05e465b0f091fe6e  virtgpu_cross_domain.o
becd9869e58c4b142d23e25795125f95f12b96681aa251e03988b1484b70d581  virtgpu_virgl.o
80ef3aaea996b8048b5436514696006e18d9e62706ff082d295a10f80e3656ae  ref/system/system/lib64/liblog.so
44be99638677ee45a4eebd8215b1cca91d4b7f20effb1cc8822177242a0209cf  ref/vendor/lib64/libdrm.so
8c3f0a3894ee5a06692ae5cf2861725105225957ffe28cb2bd4a67ba7cf591ac  ref/vendor/lib64/libbase.so
2d856e4588b3244818ff25e912cb6508dfaf0c5821c7ce63ebaf736b8d13a472  ref/system/system/lib64/libbinder_ndk.so
6c390ce7f89afaeffe7f3fb390eb03705b1670da03de10df8b04bb07eb66ba4f  ref/vendor/lib64/libcutils.so
1d920089919fa16792ffb70da76fba42ca4b76835f1d63b4c54e0509bd2d073f  ref/vendor/lib64/libgralloctypes.so
80c1cfe2d42b95865777a9ac1c91fc97f8716a1ac61b4959020c547a002fb747  ref/vendor/lib64/libhidlbase.so
a75486a04f30331d32c16fe49d4493c51476e8a7be0cd390de9213e07d794186  ref/system/system/lib64/libsync.so
d0d5f1dcff2fe5e9bea9bde379c94fed0a67805cc964aeac6566a7c419477b35  allocator-service
 0x0000000000000001 (NEEDED)             Shared library: [liblog.so]
 0x0000000000000001 (NEEDED)             Shared library: [libdrm.so]
 0x0000000000000001 (NEEDED)             Shared library: [libbase.so]
 0x0000000000000001 (NEEDED)             Shared library: [libbinder_ndk.so]
 0x0000000000000001 (NEEDED)             Shared library: [libcutils.so]
 0x0000000000000001 (NEEDED)             Shared library: [libgralloctypes.so]
 0x0000000000000001 (NEEDED)             Shared library: [libhidlbase.so]
 0x0000000000000001 (NEEDED)             Shared library: [libsync.so]
 0x0000000000000001 (NEEDED)             Shared library: [libc++.so]
 0x0000000000000001 (NEEDED)             Shared library: [libm.so]
 0x0000000000000001 (NEEDED)             Shared library: [libdl.so]
 0x0000000000000001 (NEEDED)             Shared library: [libc.so]
```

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
