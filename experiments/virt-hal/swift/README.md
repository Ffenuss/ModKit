# Android 15 AArch64 software Vulkan experiment

Build only. Separate from the active vendor and guest acceptance gates. No APK here.

The pinned API 35 r02 SDK guest contains a Vulkan loader and Ranchu host transport, no usable standalone software Vulkan driver. Android host emulator SwiftShader binaries are not guest drivers. This build targets AOSP vulkan.pastel, not a desktop JSON ICD. See ../storage/SURFACE.md for the ANGLE failure.

Run bash build.sh from this directory in a clean Ubuntu 24.04 checkout with git, CMake, Ninja, Python 3 and Android NDK 27.2.12479018 under ANDROID_HOME. See .github/workflows/swift-hal.yml. No system image edits. Source audit 52618555985, 52618661282. Platform repos under https://android.googlesource.com/platform/ at android-15.0.0_r1:

    external/swiftshader 86756f910f829bd2347dae22b33fda5158db464a
    frameworks/native f7274fca5e36082674740bc6c976f73c4578d009
    hardware/libhardware 58faa60aadb6e17fc0af9b0e5246a09ec046ec96
    system/core fc7bc8c4bfb4c6095e34ea784509dae56f25b486
    system/logging 54d3fa266d2123c0b076c646fae60d049311052a
    system/libbase 68f963c62f7fddc70c34df141d943ae0f7631020

SwiftShader input SHA-256:

    3ddf9be5c28fe27dad143a5dc76eea25222ad1dd68934a047064e56ed2fa40c5 LICENSE.txt (Apache-2.0)
    486efce8c67f8315cb314d4cca7200b98447ce6f91c8397f059deaf964baae6b src/Android.bp
    62ee470369dd002836e696be0d40f4b188ae04c0e3eb507c350d520caa51b21c CMakeLists.txt

Preserve upstream notices including bundled LLVM, SPIR-V and Marl before any distribution. No redistribution here. Android.bp declares libnativewindow, libhardware, libsync, liblog and static libarect. These are build inputs, not a measured DT_NEEDED list. CMake in this tag rejects Android in two platform branches (52618838203, 52619169019). Apply the Android WSI define and upstream Android export script, generate the real commit header and compile AHardwareBuffer external memory. Validate strict link, AArch64, SONAME, HMI, dependencies and linker namespace before installing to vendor/lib64/hw/vulkan.pastel.so. Do not select it until verified. Guest tests must independently enumerate a Vulkan physical device, select a nonempty EGLConfig, verify GLES/mapper native-buffer interoperability and pass the existing sustained lifecycle gates.
