# Companion profile integrity

Baseline 85e8b52c. The legacy publisher exports schema 1, backend none,
and unique APK digests. The companion also reads schema 2 catalogs.
Both readers must reject coercible schema numbers and sizes before comparing
the installed inventory. Matching digests alone do not establish isolation.

Run with the Android SDK configured

    ./gradlew :spacecompanion:testDebugUnitTest --tests '*ProfileIntegrityTest' --tests '*SourceIdentityPolicyTest'

For a JVM-only check compile ProfileIntegrity, SourceIdentityPolicy and
their two test classes with Java 17 language level and JUnit 4.13.2,
then run both with JUnitCore and hamcrest-core 1.3.
Seven tests passed locally on OpenJDK 21. Temporary files are synthetic
bytes. Coverage includes multi-buffer hashing, preservation of base bytes,
same-size split substitution, duplicate digests and numeric type rejection.
This run excludes Android JSON parsing, package lookup and launch.

Next Android gate: build testgame from this checkout, record its digest,
analyze it, export and reload the profile, reject a changed split before
launch, then compare the original digest again. Require independent
persistent markers across two permitted storage contexts after restart
before claiming state isolation. A normal launcher intent cannot prove it.

## Owned fixture pair on a disposable API 35 emulator

With ANDROID_HOME pointing at platform 37.0 and build tools 36.0.0,
JDK 17 or 21, Python 3, zip and adb, run from the repository root

    bash tools/build_fixture_pair.sh
    python3 tools/fixture_profile.py
    bash tools/verify_fixture_pair.sh

The dedicated fixture-pair workflow uses a fresh emulator. The script refuses
preinstalled fixture packages. Discard the emulator after testing. The pair
uses a fresh disposable key per build, so hashes differ between builds.
Never distribute these debuggable builds or their keys.

Both APKs compile the testgame Java sources with minimal activity-only
manifests. The SDK exporter verifies the APK signature and checks package,
version and launcher. The prototype profile in testgame/build/pair/profile.txt
contains a format tag, package, version code and SHA-256. It is independent
of the production Companion JSON contracts. The session checks the installed
original, signing relationship, UID and digest before initializing gameplay.
The profile selects a persistent launch counter. This synchronous check is
only for this small fixture. Android separates the two application IDs.
This requires a cooperative second build and does not virtualize an APK.

The emulator test seeds a marker only in its newly installed original,
rejects a bad profile, checks counters 1 and 2 across force-stop, and
rechecks the original path, digest, marker and absence of session preferences.
Local checks covered SDK compilation, signing, export, unchanged APK hashes
and rejection of the session APK as input. Emulator execution remains pending.

### API 35 emulator evidence, 2026-12-27

[Run 52108973144](https://github.com/Ffenuss/ModKit/actions/runs/52108973144/job/161127267239)
passed on x86_64, branch audit/fixture-api35-54739a2f, commit
1d36267d73a971cd92c1f70905b0f16e01eb5d0a (same tree as local 33df9ab).
Original UID 10209, session UID 10210. An invalid profile left no session
preferences. Valid launches recorded 1 then 2 across force-stop. Both
checks preserved the original marker, path and installed APK SHA-256
12892c4c552c4f5af6a6f313468277b511bc19c203310bccf73470b4d23c0d13.
No physical device or general-purpose virtualization was tested.
