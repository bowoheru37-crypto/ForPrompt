# FP-11 — SecureKeyStore lifecycle coverage map

Status: OPEN. Existing coverage is recorded to prevent duplicate implementation.
Reviewed branch: integration/forprompt-comprehensive-audit.
Reviewed source snapshot: 69a9640eea9a16f5e65344df56a04f233f4808f1.

## Existing verified test coverage

| Existing test | Coverage already present |
|---|---|
| SecureKeyStoreInstrumentedTest.providerKeysAreIsolatedByWorkspaceOwnerAndStoredEncrypted | Owner isolation, encrypted preference values, owner-scoped deletion |
| SecureKeyStoreInstrumentedTest.providerKeyVaultEnforcesTheCanonicalCredentialSizeLimit | Credential and provider-ID bounds |
| SecureKeyStoreInstrumentedTest.legacyCredentialAmbiguityMarkerPersistsAndIsolatedByWorkspaceOwner | Legacy migration ambiguity marker persistence and owner isolation |
| SecureKeyStoreInstrumentedTest.rotatingAnOwnersVaultKeyPreservesWorkspaceIsolation | Key rotation, immediate repeated rotation, cross-owner isolation and reload |
| BackupPolicyTest.debugVariantDisablesApplicationBackup | Debug variant backup disabled |
| BackupPolicyTest.legacyAutoBackupExcludesDeviceBoundKeysCloneAndRoomCache | Legacy backup exclusions |
| BackupPolicyTest.android12CloudBackupExcludesVaultClonesAndRoomCache | Android 12 cloud backup exclusions |
| BackupPolicyTest.deviceTransferNeverMovesDeviceBoundVaultOrClonedRepositories | Device-transfer vault and clone exclusions |

These tests do not establish key-loss recovery or deletion-failure behavior.

## Missing acceptance evidence

- Key loss: delete/invalidate the active Android Keystore alias, then verify stored ciphertext fails safely, no silent empty credential is treated as a valid key, and recovery is explicit.
- Rotation failure: failure while creating candidate key, decrypting an old entry, committing preferences, restoring old ciphertext or deleting the retired alias.
- Deletion failure: prove the app does not claim successful removal when SharedPreferences commit or Keystore alias deletion fails.
- Restore/reinstall: verify device-bound vault data is intentionally not restored from cloud backup or device transfer; confirm user-visible re-entry/recovery path.
- Backup rule validation on supported API levels and actual backup tooling, not only Robolectric XML parsing.
- An injectable Keystore/preferences seam is not currently demonstrated in the inspected SecureKeyStore constructor. Do not alter the stable constructor or add a broad abstraction without a focused failing test and compatibility review.

## Next action

Map the existing real Keystore test seam and add a focused fake only if it can preserve the production constructor contract. Do not rewrite existing rotation/backup tests. Keep FP-11 OPEN until key-loss, deletion-failure and restore evidence is recorded against exact SHA and CI run.

## Local workspace Pass 30 test update — 2027-01-02

- Note: `main` already exposes `SecureKeyStore.VaultKeyProvider` as an optional constructor parameter preserving the single-arg `Context` production call site.
- **New passing Robolectric regression (`ArchiveAndVaultRobolectricTest.vault_inspectsHealthRejectsCorruptCiphertextBlankInputsAndRollsBackFailedRotationCommit`)**: verifies blank `providerId`/alias guards, blank `rawKey` deletion, malformed non-Base64 & truncated-IV ciphertext handling, non-destructive `inspectVaultHealth()` counts, `purgeUnreadableEntries()`, and `rotateKey()` candidate-alias deletion + active-alias preservation when `SharedPreferences.commit()` fails.
- Local suite result: **20 suites, 138/138 tests, 0 fail/err/skip**. Real Android Keystore invalidation/backup-restore verification on physical hardware (and push to exact GitHub SHA) remains **OPEN / BLOCKED_EXTERNAL**.

