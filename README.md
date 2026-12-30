# Forge Studio

Forge Studio is an Android application for AI-assisted project creation and workspace management. The current codebase uses Jetpack Compose, Kotlin, Firebase (Auth, App Check, Firestore, AI Logic), Room, DataStore, and device-local encrypted storage for optional provider credentials.

## Repository layout

- `app/` — Android application module, UI, ViewModel, repositories, integrations, and Android resources.
- `app/src/main/assets/visual_lexicon_v2.json` — bundled Visual Lexicon data.
- `app/src/test/` — local JVM and Robolectric tests, including offline-first snapshot reconciliation regression coverage.
- `app/src/androidTest/` — Android instrumentation tests.
- `firestore.rules` and `firestore.test.js` — Firestore security rules and emulator-based rules tests.
- `docs/audits/STAGE_1_2_REPOSITORY_ARCHITECTURE_AUDIT.md` — repository inventory, architecture map, dependency baseline, and static audit findings.

## Build requirements

- JDK 17 or the JDK version required by the configured Android Gradle Plugin.
- Gradle 9.3.1.
- Android SDK Platform 37 (compile SDK) and an Android SDK installation.
- Android SDK Build Tools installed by the Android Gradle Plugin as needed.

The repository tracks `gradlew`, `gradlew.bat`, and `gradle/wrapper/gradle-wrapper.jar`. Use the checked-in wrapper so local development and CI use the same Gradle 9.3.1 distribution.

## Build and test

Use the checked-in Gradle 9.3.1 Wrapper so local development and CI use the same verified distribution:

```bash
./gradlew --no-daemon --version
./gradlew --no-daemon :app:testDebugUnitTest
./gradlew --no-daemon :app:lintDebug
./gradlew --no-daemon :app:assembleDebug
./gradlew --no-daemon :app:connectedDebugAndroidTest
```

On Windows, use `gradlew.bat` with the same task arguments. Android instrumentation requires an emulator or physical device.

Firestore rules tests use the committed npm lockfile and the emulator configuration in `firebase.json`. Run locally with Node.js 24 and JDK 25:

```bash
npm ci --no-audit --no-fund
npm run test:rules
```

The test project is the local demo project `demo-forprompt`; no production Firebase credentials or network services are used. Release builds require externally supplied `KEYSTORE_PATH`, `STORE_PASSWORD`, and `KEY_PASSWORD`; `KEY_ALIAS` is optional and defaults to `upload`. The build fails closed when release signing is not configured. No signing keystore or password is stored in the repository.

## Firebase configuration

No production `google-services.json` is committed. Supply a Firebase configuration file through a trusted local or CI provisioning process when a runtime Firebase project is required. Never commit service-account credentials, production secrets, provider API keys, keystores, or signing passwords.

The `.env.example` file intentionally contains no secrets. Optional third-party provider keys are entered in the app and stored in the Android Keystore-backed local vault; they are not intended to be synchronized to Firestore.

## Security and data handling

- Firestore rules enforce authenticated user ownership and validate document schemas.
- Optional provider credentials are encrypted with Android Keystore AES-GCM and stored in app-private SharedPreferences.
- Android Auto Backup and device-transfer rules explicitly exclude the provider key vault because its ciphertext depends on a device-bound Keystore key.
- Firestore snapshot reconciliation replaces only cloud-synced rows inside Room transactions and preserves pending local edits, including when a remote collection becomes empty.
- Room v3 uses owner-scoped composite cache identities and persists owner-scoped deletion tombstones and migrates v1 databases without destructive fallback. Cloud delete intents replay only for the matching authenticated UID; chat clears are server-only and timestamp-bounded.
- Local Ollama uses a dedicated no-redirect HTTP client restricted to `http://localhost:11434/v1`; Android cleartext is denied for every other destination.
- Room destructive migration fallback is disabled. Any future schema version change must include and test an explicit data-preserving migration before release.
- JKS and generic keystore files are ignored by Git.
- Do not disable TLS verification or bypass the Firestore ownership checks to work around integration failures.

## Verified repository and CI status — current checkpoint (2026-12-30)

### Branch and issue state

- `main` remains at `78fb3b56c879edf456d967cd83cebf7873793282` and is unchanged.
- Active branch `integration/forprompt-comprehensive-audit` is at `f8b1e84a6922075a86eb2fa6509594caf4371cff`, **142 commits ahead / 0 behind** main; main is the merge base.
- Only branches are `main` and `integration/forprompt-comprehensive-audit`; both currently report `protected=false`.
- Issue [#1](https://github.com/bowoheru37-crypto/ForPrompt/issues/1) is the only open issue and remains the master acceptance tracker. Issue #2 is closed. There are no open PRs; [PR #2](https://github.com/bowoheru37-crypto/ForPrompt/pull/2) reconciled main into integration only.
- No production promotion, force-push, history rewrite, branch deletion or file deletion occurred.

### CI evidence and current run

- [CI #126](https://github.com/bowoheru37-crypto/ForPrompt/actions/runs/52730742959) passed on exact SHA `cf47854df2d4e419a1ca65542840e5e5f33a6600`, including Android build, lint, unit/Robolectric, debug APK, release-signing guard, API 35 instrumentation and Firestore rules emulator tests.
- Runs #128–#132 were superseded/cancelled during follow-up commits; no incomplete run is counted as a full pass.
- [CI #133](https://github.com/bowoheru37-crypto/ForPrompt/actions/runs/52735692475) is the current exact-HEAD workflow on `f8b1e84a6922075a86eb2fa6509594caf4371cff`; both Android and Firestore jobs were queued at this checkpoint.

### Changes in the current audit pass

- `RemoteEndpointPolicy.kt` now rejects reserved local DNS zone apexes as well as subdomains for `local`, `internal`, `home.arpa`, `lan`, and `localdomain`; regression tests cover HTTPS parsing and DNS lookup.
- `.github/workflows/android-ci.yml` scans all tracked text files for common credential/private-key patterns and disallowed anonymous-auth references. Markdown is excluded from the scanner.
- Markdown-only push events skip the expensive Android pipeline. Pull-request events always run full CI so required checks are not left pending because of path filtering.
- Canonical tracking is maintained in [WORKLOG.md](WORKLOG.md), [Issue #1](https://github.com/bowoheru37-crypto/ForPrompt/issues/1), and the [Stage 3 audit ledger](docs/audits/STAGE_3_CURRENT_STATE_AND_OPEN_SOURCE_REVIEW.md).

### Remaining acceptance gates

Physical itel A70-class RAM/GC, frame pacing and thermal/battery profiling; API 24/25 compatibility and complete Maestro flows; configured non-production Firebase Auth/App Check/Firestore end-to-end tests and account-switch teardown; full endpoint/metadata/DNS and archive-import adversarial matrix; keystore restore/rotation/key-loss coverage; dedicated OSV/SCA, Kotlin/Android SAST, comprehensive secret/license/provenance review; final dead-code/dependency/documentation-drift audit; production application identity, signed release and branch protection/required checks.

**Promotion rule:** keep Issue #1 open and do not merge integration into `main` until each mandatory gate has reproducible evidence, exact-head CI is green, residual risks are accepted, and promotion is explicitly authorized. Hosted emulator results do not replace physical-device or live Firebase validation.


## Superseding audit checkpoint — 2026-12-30 18:37 WIB

- Live GitHub comparison: `integration/forprompt-comprehensive-audit` is **175 commits ahead / 0 behind** `main`; merge base is `main` at `78fb3b56c879edf456d967cd83cebf7873793282`.
- Latest observed integration workflow: [Android CI #163](https://github.com/bowoheru37-crypto/ForPrompt/actions/runs/52740466857), commit `2fe5d324286221bd800f2dcf0b61ed27f4345060`, completed successfully. Both jobs passed: Android build/lint/unit-Robolectric/debug APK/release-signing guard/API 35 instrumented tests, and Firestore security-rules emulator tests. This is hosted CI evidence for that exact SHA; it is not physical-device, live Firebase, or release acceptance.
- Branch inventory: `main` and `integration/forprompt-comprehensive-audit`; issue #1 is the only open issue; no open PRs were returned. No production merge or main-branch mutation was performed.
- Current code-size audit candidates (integration branch): `ForgeViewModel.kt` 2,097 lines / 106 functions; `ForgeRepository.kt` 1,028 lines / 29 functions; `ForgeDatabase.kt` 323 lines / 54 functions; `WorkspaceBundleIo.kt` 323 lines / 8 functions; `GitHubRepoCloner.kt` 378 lines / 10 functions; `AudioEngine.kt` 259 lines / 8 functions. These are complexity indicators, not proof of defects or duplication.
- Refactoring disposition: no speculative source extraction, behavior change, or file deletion was made during this checkpoint. The next safe simplification pass must map call sites, ownership, state transitions and test seams first, then extract only cohesive responsibilities with regression coverage. Preserve Room migration behavior, owner-scoped sync, cancellation propagation, endpoint/DNS guards, archive staging/rollback, and vault lifecycle.
- Documentation drift found: earlier README/WORKLOG/Stage 3 entries still describe CI #133 / 142-ahead state. This checkpoint supersedes those snapshots; historical entries remain preserved.
- Acceptance still open: physical itel A70-class profiling, API 24/25 and complete Maestro journeys, configured non-production Firebase Auth/App Check/Firestore E2E and account-switch isolation, adversarial DNS/redirect/metadata and archive failure matrix, vault restore/rotation/key-loss, OSV/SCA/SAST/secret/license/provenance review, final dead-code/dependency/documentation drift audit, production identity, signed release, and branch protection/required checks.
- Promotion rule unchanged: keep issue #1 open; do not merge to `main` until outstanding evidence is complete, exact-head CI is green, residual risks are accepted, and the owner explicitly authorizes promotion.


## Superseding live CI checkpoint — 2026-12-30 18:40 WIB

- A new implementation/security workflow commit arrived after the prior checkpoint: `7e121c1d2cfbfd7cd49384f9899b6c3cfe575d8e` (`ci(security): add full-history secret and dependency vulnerability scans`). It adds full-history Gitleaks scanning, Gradle dependency lock resolution, and OSV scanning for npm + Android lockfiles; it also makes a parameter-name-only cleanup in `OkHttpCallExtensions.kt`.
- Latest live comparison at this checkpoint: integration is **179 commits ahead / 0 behind** main; main remains `78fb3b56c879edf456d967cd83cebf7873793282`. The three documentation reconciliation commits are preserved; no source changes were made by those documentation commits.
- Android CI #164 ([run 52742208647](https://github.com/bowoheru37-crypto/ForPrompt/actions/runs/52742208647)) is **in progress** on exact SHA `7e121c1d2cfbfd7cd49384f9899b6c3cfe575d8e`; Firestore rules emulator job passed and Android unit/Robolectric tests were running at the check. Security scan run [#1](https://github.com/bowoheru37-crypto/ForPrompt/actions/runs/52742209003) is also in progress; full-history secret scan passed, Gradle lock resolution is running. Neither workflow is accepted as fully passed until every required job completes successfully.
- CI #163 remains a complete pass on its own exact SHA `2fe5d324286221bd800f2dcf0b61ed27f4345060`; it does not validate the new security workflow or the newer commit.
- The new workflow is an important security improvement, but dependency locking/scanning and full-history secret scanning are not yet proven green. Review scanner scope, lockfile artifact flow and actual findings after completion.
- Issue #1 remains the only open issue; no open PRs. No merge to main, force-push, history rewrite, branch deletion or file deletion.
- Existing device, API 24/25/Maestro, live Firebase, adversarial archive/network, vault lifecycle, broader SAST/license/provenance, production identity, release and branch-protection gates remain open.


## Dependency vulnerability triage — 2026-12-30 20:13 WIB

- Latest Android CI #166 passed on `fcd2fe90b9896e04ea3669c1a9806e4fb6d94cf1`: Android build/lint/unit-Robolectric/instrumented tests and Firestore emulator tests passed.
- Latest security workflow #3 failed only at OSV dependency scanning. Secret scan (full Git history), Android MobSFScan baseline, and npm/Gradle dependency lock resolution passed.
- OSV identified three Medium advisories across two npm packages: `glob 10.5.0` (GHSA-3g3m-2fjr-6pw4; fixed 13.0.7) and `minimatch 9.0.9` (GHSA-c859-jr93-m5j4; fixed 11.0.8; GHSA-g3hv-75wg-m249; fixed 11.0.1). The vulnerable entries are nested under `archiver-utils` and `exegesis` in the generated npm dependency graph.
- Remediation committed on this branch: `35f595a82abff02b41d5d7fc1141b0548955c533` replaces narrow package-scoped glob overrides with a single root npm override forcing patched `glob@14.0.9`. This should remove vulnerable glob 10 and its minimatch 9 dependency chain. This is **pending exact-head OSV confirmation**, not yet marked fixed.
- The security workflow regenerates package-lock with `npm install --package-lock-only` before `npm ci` and scans the regenerated lockfile artifact. The checked-in lockfile must be reconciled with the effective generated graph before final acceptance; do not treat a green ephemeral scan as proof that the committed lock is current.
- Do not suppress OSV findings or set `fail-on-vuln=false`. Retain fail-closed scanning and verify the next OSV report contains no affected package.
- Android CI #165 failed at unit/Robolectric tests; the immediately subsequent #166 passed on a newer exact SHA. Keep the failure in history; do not rewrite or delete it.
- Current comparison and branch inventory must be refreshed after this checkpoint; no promotion to main is authorized.


## Live checkpoint — 2026-12-30 20:20 WIB

- Branch refs: `main` = `78fb3b56c879edf456d967cd83cebf7873793282`; integration HEAD = `28315d91cb56487a4bd5a2ec8e16479136d763bc`. Compare remains **188 ahead / 0 behind**, merge base = main HEAD.
- Only two branches are present; issue #1 is the only open issue; no open PRs. Main has not been changed.
- Latest source/config commit under test: `35f595a82abff02b41d5d7fc1141b0548955c533`. The commits after it are Markdown-only audit/worklog updates.
- Android CI #167 ([run 52757587173](https://github.com/bowoheru37-crypto/ForPrompt/actions/runs/52757587173)): Firestore security-rules emulator job passed; Android build/unit/Robolectric job was still running.
- Security workflow #4 ([run 52757587599](https://github.com/bowoheru37-crypto/ForPrompt/actions/runs/52757587599)): full-history Gitleaks passed; Android MobSFScan SAST baseline passed and SARIF uploaded; npm install/ci, Firestore emulator and initial dependency setup passed; Gradle lock resolution was still running. OSV had not yet run at this checkpoint. No exact-head security PASS is claimed.
- npm remediation is committed in `package.json` as a root `glob@14.0.9` override. CI successfully regenerated the npm lock and installed the exact graph; OSV must confirm the vulnerable nested glob/minimatch packages are gone. The repository's checked-in `package-lock.json` remains an explicit reconciliation item because CI currently regenerates it before `npm ci` and scanning; do not treat an ephemeral generated lock as a committed lockfile.
- No broad Kotlin source extraction or deletion was performed in this pass. The 2,097-line ViewModel and 1,028-line Repository remain high-priority refactor candidates; responsibility mapping and targeted regression seams are required before extraction. No file deletion based only on similar names.
- Issue #1 remains open; no main promotion, force-push, history rewrite or branch deletion. Outstanding device, API 24/25/Maestro, live Firebase, archive/network adversarial, vault lifecycle, release and governance gates remain open.



## Superseding checkpoint — 2026-12-30 (dependency lock reconciliation and cancellation safety)

- Current integration HEAD: `63e9cfac96cd5c24422db0dbb55befcfce84a94e`; current `main`: `78fb3b56c879edf456d967cd83cebf7873793282`. Compare: **197 ahead / 0 behind**, with `main` as merge base. No source from `main` is pending reconciliation at this checkpoint.
- Only branches observed: `main` and `integration/forprompt-comprehensive-audit`. Issue #1 remains the sole open issue; no open PRs. No main update, force-push, history rewrite, branch deletion, or file deletion.
- npm lock reconciliation: committed CI-generated `package-lock.json` in `0e29cab916746d9f557bb7e443e7598b3c89928c`. It contains 649 package entries; the audited graph no longer contains `glob@10.5.0` or `minimatch@9.0.9`. The root override remains `glob@14.0.9`.
- Android lock reconciliation: committed generated `app/gradle.lockfile` in `490a667123c7819f8c5b47dc7ac6f8d74d810f3e`. Updated the security workflow in `1e94922fa0ceff155c5e9f6d50061acf7c115433` to install the committed npm graph with `npm ci` (no silent npm lock regeneration) and regenerate/check Android dependency locks against the committed file.
- The first new lock-drift check failed on `1e94922...` for a single generated `empty=` configuration metadata difference and the missing trailing newline; Gradle dependency resolution itself succeeded. The exact generated metadata delta has been committed in `c0c7242537a1adc0698b63e929a955e3134d31d3`. Keep that failed run in the history; do not report the current check green until the new run confirms it.
- Focused cancellation hardening: `db4f11d68eaef8f1cdedf46a65c8cce713599645` replaces clone retry fallback handling with `getOrElsePreservingCancellation`, ensuring cancellation propagates instead of becoming an ordinary failed download. Regression test committed in `63e9cfac96cd5c24422db0dbb55befcfce84a94e`.
- Exact-head workflows for `63e9cf...` are running: Android CI [run 52761492857](https://github.com/bowoheru37-crypto/ForPrompt/actions/runs/52761492857) (Firestore emulator and Android build/test jobs in progress); Security CI [run 52761493166](https://github.com/bowoheru37-crypto/ForPrompt/actions/runs/52761493166) (full-history secret scan passed; Android SAST and committed npm/Gradle lock validation in progress). Neither is counted as a full pass yet; OSV remains gated on lock validation.
- Earlier Security CI [run 52757587599](https://github.com/bowoheru37-crypto/ForPrompt/actions/runs/52757587599) returned **No issues found** with `--fail-on-vuln=true` against its downloaded CI-generated dependency artifacts. This is historical evidence only; the new exact-head run must scan the now-committed locks.
- Source audit remains in progress. No speculative large-file extraction or deletion has been made. Existing Room migration/owner scoping, sync outbox, bounded archive handling, endpoint/DNS restrictions, key-vault lifecycle, audio/runtime and UI state contracts remain protected pending focused regression coverage.

### Acceptance still open

- Physical itel A70-class profiling and end-to-end acceptance (cold/warm startup, RAM/GC, jank, thermal/battery, low storage, process-death recovery and touch/accessibility).
- API 24/25 compatibility and complete Maestro critical journeys.
- Configured non-production Firebase Auth/App Check/Firestore E2E, cross-account listener teardown, offline replay and all model-family conflict/recovery journeys.
- Adversarial DNS rebinding/mixed-answer/redirect/metadata coverage; archive ZIP bomb, disk-full, interrupted import, rollback and concurrent operations.
- Vault restore, rotation, key-loss and deletion-failure cases.
- Full OSV/SCA, Kotlin/Android SAST triage, secret scan, license and dependency provenance review against the current exact head.
- Final duplicate-responsibility/dead-code/dependency/docs-drift audit, production app identity confirmation, signed-release controls and branch-protection/required-check governance.

**Disposition:** keep issue #1 open and keep integration isolated from `main`. Emulator/CI success does not imply physical-device acceptance or zero defects. Promotion requires exact-head tests, all mandatory evidence, and explicit owner authorization.
