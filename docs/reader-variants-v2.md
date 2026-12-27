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
