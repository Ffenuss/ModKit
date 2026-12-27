# Physical ARM64 verification plan (pending)

1. Obtain explicit authorization for a dedicated ARM64 test phone with an
   existing permitted managed profile. Record model, OS build, ABI, test
   commit and consent scope without serial numbers or account data. If
   policies prohibit testing, the profile is locked or a fixture package
   is already present, stop. Do not remove packages or change policy.
2. Build a reviewed test set in a private environment with an authorized
   test signer. Record SHA-256 and certificate fingerprints of ModKit, the
   game and reader. Check that the two pinned hashes match in order and
   that the signed APKs include the intended declarations. Do not use
   disposable emulator provisioning or uninstall scripts on the phone.
3. Have the authorized operator provision the same signed game in both
   profiles, ModKit in both and reader in work via approved distribution.
   Establish personal state and capture the ordinary display. Verify
   cancellation leaves the user in the personal copy. Check the locked
   and paused states only when the operator makes them available.
4. Confirm switching, select game, review 28 sp, launch, then cold-start
   twice using approved system controls. Compare work counters, process
   identities, personal marker, installed digests and signing certificates
   using authorized diagnostics. Confirm the reader's night appearance
   and ordinary day launch separately. Never collect unrelated log output.
5. Verify unknown packages have no configuration entry. Use isolated lab
   fixtures for malformed contracts, mismatched signer, foreign identity,
   invalid value, and absent permission. Do not replace a personal APK.
   Record pass, fail or unavailable per assertion. Missing evidence keeps
   that check pending. Return the device to its operator without wiping it.

The current Java fixtures do not validate native ARM64 code execution.
