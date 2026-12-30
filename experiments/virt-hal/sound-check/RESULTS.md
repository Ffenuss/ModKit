# Android 15 audio boundary

[ACK and SDK inspection](https://github.com/Ffenuss/ModKit/actions/runs/52673808922) at 7ff6c46. Run audio-bsp/kernel.sh from experiments/virt-hal. Android common kernel 3883774301afca050e47c8c864fcdc74ee0116ea (GPL-2.0, preserve source and per-file notices), pinned archive and original config checked before enabling CONFIG_SND_VIRTIO. Embedded config compared byte-for-byte. Ephemeral module signing identity makes the Image digest run-specific. Cache contains only Image.

    fda923781419a689ce9eaade3ea846f33857e14ace85bfefa4cba3f1ac5b6b0b  Image
    c21056bec1353651797a167ebc4bb36437aa0e52e27f0af10074e95d9a0fe531  .config

QEMU 9.2.0 [device source](https://github.com/qemu/qemu/blob/v9.2.0/hw/audio/virtio-snd.c) SHA256 1df5f7076451cd601e624668b799bc1748997a89433b57b424bb8cbd4efb2936. One playback stream to a private WAV sink. No microphone or physical speaker claim. [First run](https://github.com/Ffenuss/ModKit/actions/runs/52675792007) assigned sound PCI 01, SurfaceFlinger aborted repeatedly. [Fixed topology](https://github.com/Ffenuss/ModKit/actions/runs/52676877087) at 1f314f0 uses 06, preserves GPU placement. [Logs](https://github.com/Ffenuss/ModKit/actions/runs/52676877087/artifacts/18211020613). On x86-64 API35 emulator APK, AArch64 TCG, floor 3, AVB 1322 ms, init 2732 ms, second stage 10066 ms, observed 165046 ms, QEMU peak RSS 1537304 KiB.

    [    0.976999][    T1]   #0: VirtIO SoundCard at pci/0000:00:06.0/virtio4
    I RenderEngine: renderer  : softpipe
    W FactoryHal: hasAidlHalService android.hardware.audio.core.IModule/default: false
    W FactoryHal: hasAidlHalService android.hardware.audio.effect.IFactory/default: false
    [  152.109548][    T1] init: Service 'audioserver' (pid 308) received signal 11

Only enumeration and renderer gates passed. No PCM transfer, AudioFlinger registration, audio policy readiness, boot completion or new DRM presentation evidence.

[Stock checkvintf](https://github.com/Ffenuss/ModKit/actions/runs/52674109824) rejected the SDK's actual 7.1 IDevicesFactory and 7.0 IEffectsFactory as deprecated at 202404. Diagnostic tree only. Do not ship these, lower FCM or rely on Ranchu NullSink. Core and effect AIDL 1–2 are listed. [Source review](https://github.com/Ffenuss/ModKit/actions/runs/52674672775) of [AOSP android-15.0.0_r1](https://android.googlesource.com/platform/hardware/interfaces/+/refs/tags/android-15.0.0_r1/audio/aidl/default/) (Apache-2.0), primary/StreamPrimary.cpp SHA256 09a1ea008551a99bf7ff1f239978a2a4fa459bc9cb5e45ac7a6d36a7a5113f66. StreamPrimary uses StreamAlsa. Next build the actual Soong service and effect factory with libaudioserviceexampleimpl, libaudio_aidl_conversion_common_ndk, libaudioaidlcommon, libaudioutils and libtinyalsav2 or extract matched AIDL binaries from a verified Android 15 ARM64 target. Exclude stub routes, declare only attached PCM playback, check mixer and PCM device nodes, service contexts, ELF closure and VINTF with the new config before testing. Require nonzero guest test PCM in the host capture and reject any audioserver crash in the integration test.
