# AArch64 virt graphics bring-up gate, Android 15

Base 75c9ddf. This directory stages three real upstream declarations in a disposable workspace. It does not supply a bootable vendor partition. No service, binder object, signing key or verified state is simulated.

## Reproduction

Use a fresh checkout on Ubuntu 24.04 x86_64 with JDK, Android command-line tools, e2fsprogs, erofs-utils and the packages in .github/workflows/virt-hal.yml. Run from experiments/virt-hal once per clean workspace.

```
python3 -u inspect_hal.py
bash archives.sh
bash reference.sh
bash verify.sh
```

sources.lock pins the inspected subset by repository, revision, relative path and SHA-256. Resolve each under https://android.googlesource.com/<repository>/+/<revision>/<path>. This is an inspection manifest, not a complete Soong checkout. For implementation use full projects at these revisions. DRM HWC3 uses 6e158615ef02ea7b3da95ef8028ef3369125efca (Apache 2.0 NOTICE), minigbm uses android-15.0.0_r1 (Chromium OS BSD terms in LICENSE, preserve per-file notices), platform interfaces and libcutils headers use android-15.0.0_r1 (AOSP Apache 2.0, retain file notices). SDK reference inputs are for local inspection only under the SDK terms. No redistribution of the SDK, ELF files or source snapshots in CI artifacts.

## Proposed arm64 product

graphics.mk selects Soong modules. stage.py checks the three supplied fragments and copies them unchanged under candidate/vendor/etc/vintf/manifest for review. Use the modules' own installation rules in Soong to avoid duplicate instances. The product must provide its own device manifest with target-level 202404. Do not inherit Ranchu manifests or raise their level. See [FCM](https://source.android.com/docs/core/architecture/vintf/comp-matrices) and [matching rules](https://source.android.com/docs/core/architecture/vintf/match-rules).

| Component | FCM 202404 | Candidate |
|---|---|---|
| IComposer/default | AIDL 3 | DRM HWC3 V3 |
| IAllocator/default | AIDL 1–2 | minigbm V2 |
| native mapper | 5.0 regex .* | mapper.minigbm 5.0 |

The full matrix.tsv comes from the pinned source XML. Unspecified optionality is preserved. A matrix entry alone does not mandate every feature on every device. For this BSP require all three graphics entries, usable DRM card/render nodes, KMS scanout, fences, dma-buf import, compatible strides, formats and modifiers, CPU mapping and an actual software EGL/GLES implementation. minigbm virtgpu.c is a buffer backend. It supplies no GLES renderer. A Mesa software path still needs an Android build and a buffer interoperability test. Verify allocator mapper suffix, client composition and scanout on the selected virtio-gpu device before claiming a frame.

For the boot/security gate resolve default KeyMint 1–3, SecureClock 1, SharedSecret 1, Gatekeeper 1 and applicable provisioning, AuthSecret and Weaver requirements against the product and VTS. Require genuine trust storage, rollback protection and FBE. Check Health 3, Power 5, Thermal 2, Memtrack 1, boot control for A/B and the feature-specific CDD/VTS requirements separately. No optional StrongBox or other hardware capability may be inferred from the matrix. Also needed are init rules, enforcing device policy, fstab, signed partitions, kernel compatibility, vendor linker namespaces and active APEX manifests.

## Scope of the probe

verify.sh compiles the pinned stable C mapper header and links address references to both exported descriptor objects with NDK 27.2.12479018 API 35 and -z defs. This tests direct ELF linkage only. It does not execute or resolve the full transitive dependency graph. Source probes use only the locked subset and public NDK. They report first missing headers. A full HAL build requires Soong, generated frozen AIDL NDK headers, platform binder headers and vendor variants of the dependencies in evidence.txt. First missing headers are not proof of impossible compilation.

The reference is sdk_phone64_arm64 AE3A.240806.019/12368160, Ranchu target-level 7. Stock checkvintf comes from a different AOSP build 17174557. Its --check-one and --check-compat exit codes are recorded independently. CI success means the diagnostic ran. It does not certify compatibility. The next decisive test requires matching Android 15 Soong vendor outputs and target-files with real APEX metadata and kernel config. Run check_target_files_vintf on that set before Android boot. The available 95 GB/16 GB budget was used only for selective inspection and cross-linking. No full AOSP build, VM boot or physical ARM64 execution was attempted.

## Results

[CI 52435101885](https://github.com/Ffenuss/ModKit/actions/runs/52435101885), 269ce73e9eb8a798f335e5290c3128aded3292cf, [text logs and matrix](https://github.com/Ffenuss/ModKit/actions/runs/52435101885/artifacts/18108454055). Source FCM comparison in 52434138601 and installed FCM comparison in 52435101885 passed for the three declarations. Official apexd_host populated tree/apex from extracted partitions. Reference --check-compat exited 0, vendor --check-one 0, system --check-one 70 with legacy HIDL metadata errors. No kernel arguments supplied. No generic vendor was passed to checkvintf. All three actual implementation compile probes failed on headers listed below in evidence.txt. Only the AArch64 ABI consumer linked.
