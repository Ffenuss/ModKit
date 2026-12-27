# Owned display settings v1

This supersedes the original one-game display selector for the managed
debug workflow. The old independent package-pair scenario remains separate.

An owned developer declares exactly one preset as activity metadata
`dev.modkit.optin.DISPLAY`. The grammar is
`v1:<packageVersionCode>:<key>:<type>:<default>`. Only these rows are supported.

| Package | Explicit component suffix | Version | Key | Type | Allowed defaults |
|---|---|---|---|---|---|
| dev.modkit.fixture | .ProfileGame$Configured | 1 | textSp | int | 24, 28 |
| dev.modkit.reader | .Reader$Configured | 1 | theme | enum | night, sepia |

No dynamic destinations, code or file paths are interpreted. DisplayContract
checks exact field count, type, domain, package and version. An unknown
package cannot join by copying the metadata. General analysis and ordinary
launch remain independent of this setting. Extending this trusted set needs
a reviewed endpoint, receiver, allowed domain and build-time digest.

The user confirms the switch, selects an app to inspect, reviews the
derived key and value, then taps to launch. ModKit recomputes the typed
preset and APK hash before dispatch. The analysis record persists under
modkit.analysis.v1. The typed preset is rebuilt from signed metadata, held
in memory and compared on tap. Debug pins list game and reader SHA-256 in
DisplayContract order. Both APKs must match the host signature. The digest
covers the signing block. The explicit endpoint requires the host's
signature-level OWNED_DISPLAY permission. Both receivers independently
verify managed status, signature, permission owner, endpoint, declaration,
single APK and digest. The profile extra is v1.<package>.1.<sha256> and
the declared key carries an Android Integer or String. Unknown settings
have no implementation. No configuration is passed through ADB.

The single CI job runs ContractChecks on the JVM including foreign profile,
wrong type, value and schema. Emulator cases exercise absent and invalid
metadata, signer, version, hash, permission rejection, game cold starts
and the reader appearance. The test signs all approved artifacts in one
job. Never distribute the ephemeral key.

## Evidence

Run 52115916281 exposed a navigation bug on both OS versions. Returning
to the host after the game resumed the previous fixture. Configured
activities now have dedicated task affinities and launch with NEW_TASK.

[Run 52117120060](https://github.com/Ffenuss/ModKit/actions/runs/52117120060)
at 1457eb73f73a1fc73d41c8a149f222d7cc10de38 passed on API 29
(job 161153208638) and API 35 (job 161153208301). Both x86_64 emulators
rejected the five incompatible builds and denied direct shell access to
both endpoints. The game reported 28 sp across two cold starts and the
reader reported Night in its UI and logged its own digest. APK comparisons
and the personal state marker passed. No pixel measurements, third-party
app execution or physical ARM64 test was performed. Foreign profile and
typed payload negatives ran on the JVM. See arm64-owned-display-plan.md.
