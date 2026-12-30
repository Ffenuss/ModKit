# Android 15 AArch64 software Vulkan experiment

Integrated in the experimental vendor. Guest acceptance remains blocked. No APK here.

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

Preserve upstream notices including bundled LLVM, SPIR-V and Marl before any distribution. CI cache is for the experiment only. Android.bp declares libnativewindow, libhardware, libsync, liblog and static libarect. These are build inputs, not a measured DT_NEEDED list. CMake in this tag rejects Android in two platform branches (52618838203, 52619169019). Apply the Android WSI define and upstream Android export script, generate the real commit header and compile AHardwareBuffer external memory. Validate strict link, AArch64, SONAME, HMI, dependencies and linker namespace before installing to vendor/lib64/hw/vulkan.pastel.so. Do not select it until verified. Guest tests must independently enumerate a Vulkan physical device, select a nonempty EGLConfig, verify GLES/mapper native-buffer interoperability and pass the existing sustained lifecycle gates.

## Runtime checkpoint c853137dd338c50f7ddd6f96b204a75a8da8371b

Android 15 x86-64 emulator, ordinary instrumented APK, QEMU TCG AArch64, one vCPU, 1024 MiB guest. No ARM64 phone test. No user package.

1. Build 52622497770 linked the Android module. 52641422672 showed a vendor_file denial on the Vulkan HAL. Build 52641759730 at 07f91ccddb861abe08882ef9bf3bd7b95f83257c removes libandroid, records the original successful enumeration result and preserves the native AHardwareBuffer implementation. Actual DT_NEEDED liblog.so, libnativewindow.so, libsync.so, libm.so, libdl.so, libc.so. Strict link, SONAME vulkan.pastel.so, global HMI (248 bytes). SHA256 b1568085b60d4f53d23a8606747ca6516977eef2ab1bea0a53d5d9ce6f06f25e before strip, 940db638853ba3619ae937c78ba4bbe9f2165e2f861fddd1301f9344a9d84a27 installed.
2. 52644537110 enumerated SwiftShader but libdrm.so was denied. 52645959127 checked the byte-identical SDK dependency closure and SP-HAL file labels. 52646522408 reached GLES. 52647861127 applied the standard allocator client role to DRM Composer. 52648288241 found interface version query failure.
3. 52650345018 built the allocator with platform Binder stability, AIBinder_markVintfStability@LIBBINDER_NDK30. SHA256 03619afd8be13db3dabfea3072c65759e276efa7335b7733ea39dcc7004ca918. 52651547393 reached mapper/minigbm service discovery. 52652980230 validated its exact service type. 52653367510 failed at RegisterHotplugHandler after a denied uevent socket create.
4. BSP policy for this DRM Composer only includes receiving kernel hotplug events. 52655020406 sustained composer but Skia failed after metadata memfd denials. 52656386200 validated access to allocator tmpfs file descriptors for SurfaceFlinger (read/write/map/getattr, no open/execute), policy checks and vendor build. Vendor before AVB footer SHA256 2dad0b87f4b75f91def7b23d8cb83f2c0f18af022bb88655873738ef29e75599.
5. Final run https://github.com/Ffenuss/ModKit/actions/runs/52656771558 FAILED sustained service gate. Artifact 18201054227 includes UART, not raw logcat. Private guest capture 326250 bytes SHA256 cf6c1af9422f1c10f201572f973b47e69186113607fbaa2ef1b958256eddf9df. Host ms AVB 1082, init 2491, second stage 9200, observation 210076. Peak sampled QEMU RSS 1531916 KiB. Guest PID 309, RenderEngine thread 372:

    I PastelProbe: vkEnumeratePhysicalDevices success count=1 list=0
    I PastelProbe: vkEnumeratePhysicalDevices success count=1 list=1
    I RenderEngine: renderer  : ANGLE (Google, Vulkan 1.3.0 (SwiftShader Device (LLVM 10.0.0) (0x0000C0DE)), SwiftShader driver-5.0.0)
    I RenderEngine: version   : OpenGL ES 3.1.0 (ANGLE 2.1.0 git hash: unknown hash)

This proves a usable GLES context past EGL selection. Numeric EGL_CONFIG_ID was not captured. No confirmed presentation. Allocator and composer started once with zero exits over 132.77/132.49 guest seconds. SurfaceFlinger and zygote each started ten times and exited nine times. No SystemServer info marker. First fault in thread 373:

    Fatal signal 11 (SIGSEGV), code 2 (SEGV_ACCERR)
    #00 pc 0000000000001000 [anon:swiftshader_jit]
    #01 pc 000000000081fd00 /vendor/lib64/hw/vulkan.pastel.so (BuildId: 722c361c661ed8c22253aebcb0298b0d898f864e)
    avc: denied { execmem } for comm="surfaceflinger" scontext=u:r:surfaceflinger:s0 tcontext=u:r:surfaceflinger:s0 tclass=process permissive=0

Stop this in-process LLVM JIT route under the current enforcing policy. Do not enable insecure execmem or change the security gates. Next evaluate a supported VirtIO GPU Vulkan protocol with rendering outside the guest process, or a documented interpreter-only renderer. Require actual Vulkan enumeration, EGL/GLES and a presented frame before accepting any alternative.

Reproduction sequence on the dedicated branch: swift-hal.yml and binder-abi.yml populate the two separate build caches, storage.yml verifies pinned ELF inputs and builds the vendor, apexboot.yml pins its SHA and runs the APK. Cache entries are ephemeral. On misses reproduce from source and compare before use. The BSP also needs the historical ACK, QEMU and graphics inputs listed in those workflows.
