Android 15 parcel library checkpoint

Run bash aidl15.sh parcels in a fresh checkout, then bash aidl15.sh platform for the separate unresolved platform compile gate. The full invocation requires both. CI commits containing [aidl15] run both. No HAL binary or vendor image is emitted.

AOSP android-15.0.0_r1, frameworks/native Binder platform header and hardware/interfaces frozen allocator V2, common V2, graphics.common V5. See aidl15.lock for paths and SHA256. Respect upstream Apache 2.0 notices. Google SDK Build Tools 35.0.0 aidl (digest checked), NDK 27.2.12479018, API 35 arm64, --structured --stability=vintf. No generated code or SDK binaries redistributed.

CI 52435847024 compiled both ARM64 parcelables. CI 52435949948 linked their serialization with NativeHandle and ExtendableType and -z defs, then failed at binder_manager.h:21 missing android/llndk-versioning.h. CI 52436285510 did not locate this header among eight candidate roots. Next inspect Soong exported headers and generated LLNDK versioning headers for the exact tag. Do not define missing annotations manually. This is not an allocator service or mapper build.

SHA256 from 52435949948
1b3850f40d3a78ad324e3873db7d798be311ad2c049f858c2dea5a3ff96c5335  AllocationResult.h
042624e4e31b266dd5a5cc1b3ce4fe05c815f4978b7b4118b11c7ea2fe5c3f5a  BufferDescriptorInfo.h
e5891330975f59f216c63da574bc7fd84b8243e1193af8b0e4e1801118eba502  liballocator_parcels.so

## LLNDK provenance (supersedes missing-header diagnosis)

CI 52436567625 and 52436755518 traced android-15.0.0_r1. This is a checked-in Apache 2.0 platform header. No generation or rewriting is needed.
- [Binder Android.bp lines 85,112,116](https://android.googlesource.com/platform/frameworks/native/+/refs/tags/android-15.0.0_r1/libs/binder/ndk/Android.bp#85) exports libvendorsupport_llndk_headers.
- [Soong cc/library.go lines 805–806](https://android.googlesource.com/platform/build/soong/+/refs/tags/android-15.0.0_r1/cc/library.go#805) reexports Export_llndk_headers.
- [Header module](https://android.googlesource.com/platform/system/core/+/refs/tags/android-15.0.0_r1/libvendorsupport/Android.bp) exports include_llndk. [Source](https://android.googlesource.com/platform/system/core/+/refs/tags/android-15.0.0_r1/libvendorsupport/include_llndk/android/llndk-versioning.h) is fetched verbatim and digest-checked by bash aidl15.sh. Run in a clean directory with the existing SDK environment. The syntax-only gate checks inclusion, not runtime service availability.
