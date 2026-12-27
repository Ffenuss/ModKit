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
