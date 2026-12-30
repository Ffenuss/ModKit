# Android 15 Audio AIDL V2 build boundary

[Run 52679627664](https://github.com/Ffenuss/ModKit/actions/runs/52679627664) at 77224e613bcd08c722c8b32abefe879909f0453e. Run bash audio-v2/build.sh from experiments/virt-hal on a fresh Ubuntu 24.04 runner with Android SDK. Fails closed at main.cpp. See revisions, native.lock, ../composer.lock and build.sh for tag android-15.0.0_r1, commits and tool pins. AOSP interfaces Apache-2.0, tinyalsa_new BSD, tinyxml2 zlib, fmt MIT, preserve upstream notices. Local change to BiquadFilter.h corrects a misspelled assertion operand, retaining the check.

Core and effect V2 generated from frozen AIDL with their own version hashes and imported common, FMQ and sounddose snapshots. Combined Binder link probe uses -z defs and exports BnModule and BnFactory, imports libbinder_ndk, liblog, libc++_shared, libm, libdl, libc. Do not deploy this probe as an interface library. Real tinyalsav2 linked with libc and libdl, exports pcm_open, pcm_write and mixer_open. Four unlinked implementation objects compiled. SHA256 from the run:

    98eb31476dda5407f21a80b9064fd98e68a1558c4b9f659b214084226f4057e8  libtinyalsav2.so
    5096f6cadf1bb27e4cfc54d31e34f743c4b64eae4f72a3f6115818a3b94868c5  hal/audio/aidl/default/android.hardware.audio.service-aidl.example.rc
    0393c786b8771ae2150b84083b8385e0e051401cd312a4797a47d4180a8cd782  hal/audio/aidl/default/android.hardware.audio.service-aidl.xml
    3365dd6065666c83631cc5acaee2d5c09022120bdcb230162ba5c99078b17bbe  hal/audio/aidl/default/config/audioPolicy/audio_policy_configuration.xsd
    ce85802919d59e2b78487c5addb6b516d9cee81892b4a77adf7f840e50c7dfff  hal/audio/aidl/default/config/audioPolicy/engine/audio_policy_engine_configuration.xsd
    d7bc5d9c6c435b5e4a5c0ff2b6733405d8a8bc2d9f9fb05276be259f0ab2e4ce  EffectFactory.cpp.o
    094d03114d76e0028a084a20aa079ba592be8bb8a47ff56d2105beca72bcf81b  ModulePrimary.cpp.o
    9f7af84ba995734157aea73c47fe102049200ea6f7e97a81b7fff8bb6a05cc6e  StreamAlsa.cpp.o
    7f6bdaf63dbf5b25a5e2876d04203c6050b39dd4a705c24a0c7339d8df881b0f  StreamPrimary.cpp.o
    9738c817ab1b3d55e05bc14aaaffbf3dac84a71f6b8e39079df1d0fb7a025e76  libmodkit_audio_ipc_probe.so

First compiler failure:

    AudioPolicyConfigXmlConverter.h:28:10: fatal error: 'android_audio_policy_configuration.h' file not found

Next run AOSP xsdc for both xsd_config modules in hal/audio/aidl/default/config/audioPolicy and engine with packages android.audio.policy.configuration and android.audio.policy.engine.configuration. Provide generated parsers and libxsdc-utils, then compile remaining dependencies and link the actual service. No hand-written schema substitutes.

The original RC points inside /apex/com.android.hardware.audio. Stock XML advertises IModule/stub and unrelated devices. Neither is installed. Require product policy, executable path and VINTF matching actual playback-only hardware, effect plugin closure, platform hal_audio_service contexts, neverallow and target checkvintf before boot. Reject any silent fallback. No Binder registration, policy, PCM or Android boot result from this compile-only job.
