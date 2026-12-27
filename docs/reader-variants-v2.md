# Reader variants v2

This replaces the reader row of owned-display-v1.md. The game stays on v1.
The reader's signed activity metadata must contain exactly eight tokens,
for example `v2:1:theme:enum:night:textSp:int:24`. Package version 1,
field order and types are mandatory. Allowed themes are night and sepia.
Allowed text sizes are 24 and 30 sp. Android extras must be String and
Integer respectively. The approved receiver checks both before rendering.

In the authorized work profile choose the reader, review the preview,
select theme and size, enter a name or keep the suggested one, then save.
Up to eight names are stored in private ModKit preferences in this profile.
Changing the draft requires a new save. Replacing a name is explicit.
A confirmation shows the saved name, theme and size before launch. Cancel
leaves the saved record unchanged and does not dispatch an intent.

Names have 1 to 32 letters, numbers, spaces, underscores or hyphens.
Records bind the name and typed parameters to v2, the package, version
and full signed APK digest covering the metadata. The CRC detects accidental
damage only. It grants no permission. The same-signer requirement,
signature permission and debug build pins remain mandatory. A different
approved APK requires new pins and newly saved, confirmed variants.
The current trust list cannot authorize arbitrary upgrades. Any reader
preparation failure conservatively marks prior variants stale. A stale or
damaged record can only be recreated from validated defaults. Selection
is checked again after consent. Work settings do not travel to personal
storage. The reader receives settings per launch, without rewriting the APK.

JVM tests exercise invalid or missing fields, wrong types, an incompatible
schema, name and APK substitution, and damaged stored bytes. The Android
scenario saves two variants, cancels a confirmation, applies sepia at
30 sp, restarts both apps, loads the first variant and applies night at
24 sp. The personal copy must still launch in day mode. See
arm64-owned-display-plan.md before any authorized physical testing.

## Verified checkpoint

[Run 52118723308](https://github.com/Ffenuss/ModKit/actions/runs/52118723308)
at 7294fbb530db8f1e267b0f356e747273f16a6ab3 passed API 29
(job 161158365657) and API 35 (job 161158365131), both x86_64. Both logs
confirm 34 JVM checks, cancellation, variant 2 Sepia 30 sp, restored
variant 1 Night 24 sp and personal Day 24 sp. Both APK comparisons
passed. The UI evidence comes from rendered accessibility labels, not
pixel measurement. A real update with retained records and an ARM64
device remain untested.

## Signed package update experiment

This extends the reader pilot to a fixed per-version APK allowlist.
The debug host asset contains the game digest followed by the exact
digests of Reader builds 1 through 4. Hashing covers signed metadata.
Both the stored profile and launch identity include the actual package
version, for example v2.dev.modkit.reader.2.<sha256>. The receiving app
also rechecks its installed version, contract and digest.

Only the dedicated CI workflow passes --exercise-reader-updates to the
emulator-only harness. No app update operation was added to ModKit.
Android shares package code between the users. Updating intentionally
changes both APK paths/bytes, while app data should remain independent.
The harness compares installed bytes to each intended build, checks
the original UID, personal file marker and work-side accepted launch
count. The negative signer sample must fail through Package Manager.

| Reader version | Declaration | Required outcome |
| --- | --- | --- |
| 1 | v2, night 24 | Two saved variants, two confirmed opens |
| 2 | v2, night 24 | Replace while confirmation is visible. Old tap must fail and both names must remain stale. Save and approve variant 3 |
| 3 | incompatible v3 | No application. Prior records remain locally |
| 4 | v2, sepia 30 | Show three stale records. Save and approve variant 4 |

This tests one specific race window between the preview and final
confirmation. It does not schedule a replacement within the last few
instructions of intent dispatch. No automated migration, deletion of
Reader or silent reuse of old settings is permitted in this experiment.
