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

## One-click debug APK, full QA and evidence bundle

Open [Android CI](https://github.com/bowoheru37-crypto/ForPrompt/actions/workflows/android-ci.yml), select integration/forprompt-comprehensive-audit, and choose **Run workflow**. One dispatch builds the debug APK and runs unit/Robolectric, lint, API 35 instrumentation, API 24/25 compatibility, Maestro UI journeys, Firestore emulator rules, Gitleaks, MobSFScan and OSV dependency checks.

Download the forprompt-complete-qa-evidence artifact from the same run. It is designed to include available APKs, test reports, Maestro screenshots/recordings, Markdown and HTML summaries, a JSON manifest and SHA-256 checksums. Evidence collection runs even if a test job fails; failed/skipped results remain visible.

Five Maestro journeys capture screenshots at navigation, JS sandbox output, offline Brain persistence, theme/Create tabs and Codex persistence checkpoints. Hosted emulator evidence does not replace physical itel A70 profiling or live Firebase Auth/App Check acceptance. The debug APK is not a production-signed release.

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


## Verified repository and CI status — 2026-12-30

- Repository: https://github.com/bowoheru37-crypto/ForPrompt
- Active audit branch: integration/forprompt-comprehensive-audit
- Current code head: 8bd82661897bc642393e6caaba8bac2cf2261e41 (validated code SHA); latest branch HEAD is ebcfc48cb62c9b8eb89765c0e313dbbc9588d6dc (documentation-only update).
- main: 78fb3b56c879edf456d967cd83cebf7873793282 (unchanged).
- Compare: 227 ahead / 0 behind; merge base is main. Only main and the integration branch exist. Issue #1 is the only open issue; no open PRs.
- No merge, force-push, history rewrite, branch deletion or source-file deletion was performed.

### Exact-head validation

Android CI #52771171078 on 8bd8266:
- Unit and Robolectric: 103 tests, 0 failures, 0 errors, 0 skipped (JUnit report artifact uploaded).
- Android lint: passed.
- Debug APK assembly and upload: passed.
- Release signing fails closed when production signing secrets are absent: passed.
- Firestore security rules emulator: passed.
- Android API 35 instrumented tests: passed. Android CI run completed successfully.

Security CI #52771171764 on the same code head: all jobs passed.
- Full-history Gitleaks: passed.
- MobSFScan source scan and manifest triage: passed. The android_task_hijacking2 source-only finding is accepted only after workflow verification of targetSdk=37, exactly one exported .MainActivity launcher, and empty launcher task affinity. Original SARIF remains uploaded. Other findings remain available for manual review.
- Committed npm/Gradle lock verification: passed; npm uses npm ci, and Gradle lock regeneration produces no diff.
- OSV with --fail-on-vuln=true: No issues found.

### Changes in this audit pass

- Committed the resolved npm and Android dependency lockfiles; removed the previously identified nested glob@10.5.0 / minimatch@9.0.9 graph from the committed npm lock.
- Centralized cancellation-safe Result fallback and bounded/cycle-safe exception-cause traversal. Preserved nested coroutine cancellation through Firestore stream handling and repository file reads.
- Added a shared bounded stream-copy/read implementation with one-byte look-ahead, zero-length-read forward progress and cooperative cancellation. Reused it for HTTP response bodies, workspace import, AI attachment/audio/video/WASM input, GitHub archive download/extraction and bounded editor reads.
- Added transient media cleanup for request-scoped bitmap/byte buffers while retaining generated output images used by the UI.
- Hardened clone promotion rollback reporting and regression coverage; bounded WebView JavaScript bridge output to 64 KiB before JSON processing.
- Added regression coverage for stream limits/zero reads, cancellation propagation, clone restoration, cause-chain cycles/depth, and bridge response limits.
- Added exact-manifest SAST triage and retained Android unit/Robolectric reports as CI artifacts, including on failure.

### Open acceptance gates

- Physical itel A70-class testing and profiling: startup, RAM/GC, frame jank, thermal/battery, low storage, process death/recovery, touch and accessibility.
- Android API 24/25 compatibility and complete Maestro critical journeys; hosted API 35 emulator does not prove these.
- Configured non-production Firebase Auth/App Check/Firestore E2E, cross-account listener teardown, offline replay and model-conflict recovery.
- Adversarial DNS rebinding/mixed answers/redirect/metadata tests; ZIP bomb, disk-full, interrupted import, rollback and concurrent clone/import cases.
- Vault restore/rotation/key-loss/deletion-failure tests.
- Manual triage of remaining MobSFScan SQL/WebView/backup findings, license/provenance review, production app identity and signing controls.
- Full source-wide dead-code/duplicate-responsibility verification and branch-protection/required-check governance. GitHub branch-protection API inspection was unavailable (403), so its state is unverified.

Disposition: keep issue #1 open and retain the integration branch. Hosted CI success is not physical-device acceptance and does not prove the absence of all defects. Promote to main only after remaining acceptance evidence is complete and the repository owner explicitly authorizes promotion.


## Superseding live repository checkpoint — 2026-12-30 (documentation reconciliation complete)

This checkpoint supersedes older branch counts and current-head claims above. Historical CI records remain scoped to their exact SHAs.

- Current integration HEAD: `6182fbd494fa8b02e901667ee5c654fd56a30284` (three documentation-only commits).
- Latest application/source HEAD: `3c549356b2e609704ee7b3830cb2948afdd40226`.
- Current `main`: `ffe58302e0efd9139029c04d5ac4bb5ade87f076`.
- Live comparison: integration is **232 ahead / 1 behind** main; merge base remains `78fb3b56c879edf456d967cd83cebf7873793282`.
- Draft reconciliation PR #3 (head `main`, base integration) is open and GitHub reports `mergeable=false`; it contains 43 changed files. It has not been merged. This is an integration-only reconciliation, not a production promotion.
- Issue #1 remains open and is the master acceptance tracker. No force-push, history rewrite, branch deletion, or production promotion occurred.

### Confirmed failure on the new main commit

Android CI run [52792769533](https://github.com/bowoheru37-crypto/ForPrompt/actions/runs/52792769533) failed during Kotlin unit/Robolectric compilation with unresolved reference `default_web_client_id`.

Root cause confirmed:
- `app/google-services.json` is not committed on main, by design.
- The Google Services Gradle plugin uses WARN behavior when Firebase configuration is absent.
- Main's `AuthManager.kt` statically references `R.string.default_web_client_id`, but that generated resource does not exist without the JSON configuration.
- The integration branch already uses dynamic resource lookup and a clear runtime configuration error, allowing builds without a Firebase config. Preserve this behavior; never add a dummy client ID or commit production Firebase configuration.

The main commit also introduces owner-scoped vault work, Blood and Mungil interpreters, audio/runtime changes, additional tests, and four Maestro flows. These overlap with later integration implementations. Review and reconcile them file-by-file; do not overwrite integration wholesale.

### CI evidence boundary

- Android CI #52771171078 and Security CI #52771171764 passed on exact code SHA `8bd82661897bc642393e6caaba8bac2cf2261e41`.
- No push-event workflow run was returned for application/source HEAD `3c549356...`. It is not claimed as exact-head validated. The three latest commits only update README, WORKLOG, and the Stage 3 audit; Android CI is configured to skip Markdown-only pushes.
- Main's newer commit has a failed Android CI run. No exact-head green validation exists for the new main changes.

### Outstanding acceptance gates

Physical itel A70 profiling; API 24/25 and complete Maestro execution; configured non-production Firebase Auth/App Check/Firestore and cross-account E2E; adversarial DNS/archive/disk-full/rollback/concurrency tests; vault restore/rotation/key-loss/deletion-failure tests; manual SAST triage and license/provenance review; full dead-code/duplicate-responsibility audit; production app identity/signing; branch protection and required-check governance.

**Disposition:** keep issue #1 open and PR #3 draft. Resolve conflicts and the missing generated-resource build failure before considering reconciliation complete. Do not promote integration to main without exact-head CI/security passes, all remaining evidence, and explicit owner authorization.


## Superseding execution ledger — 2026-12-30 (exact code SHA d1f9556; API 35 instrumentation in progress)

### Repository reconciliation
- Production/default `main`: `ffe58302e0efd9139029c04d5ac4bb5ade87f076` — unchanged.
- Active work branch: `integration/forprompt-comprehensive-audit`.
- Latest application/source SHA under validation: `d1f95562225ebc178e8c103796f6ca49911ae290`.
- Live comparison at this checkpoint: integration **241 ahead / 0 behind** main; merge base is main HEAD.
- Main's one previously-unmerged commit was brought into integration using PR #3 (main -> integration). PR #3 is merged with merge commit `448060980774ea3a73f12f4d99e1ad0993d9b3e2`. This was not a production promotion.
- Branch inventory: `main` and `integration/forprompt-comprehensive-audit`. Issue #1 remains the only open issue and master acceptance tracker.
- No force-push, history rewrite, branch deletion, or production/main update occurred.

### Integrated implementation and hardening
- Reconciled the Blood and Mungil offline interpreter feature path into Runtime Models, PolyglotRuntimeEngine dispatch, Runtime Lab, syntax highlighting, Studio, Knowledge/Skills catalog and deployment templates.
- Added four Maestro critical journey files (navigation/hub, Codex sandbox, offline Brain/sync status, theme/Create tabs). They are committed but still require actual emulator/device execution.
- Added bounded interpreter parsing and runtime budgets: 64k source, 16k tokens, 16k string, 4,096 collection items, 128 call arguments, nesting/recursion depth 48, output budget 32k, step budget 40k and 2.5s runtime guard. Formatters and concatenation are bounded.
- Preserved the integration branch's dynamic optional Firebase client-ID lookup. The prior main-only static `R.string.default_web_client_id` compile defect is not reintroduced; no dummy Firebase config or credential was added.
- Workspace URI display-name helper now supports a bounded caller-provided fallback and safe missing-column behavior.
- SecureKeyStore adds per-owner active key aliases and AES-GCM key rotation with rollback protection. An instrumented owner-isolation/rotation test is included.
- Archive clone path adds disk free-space headroom and compression-ratio guard while preserving existing bounded stream, path, DNS, TLS downgrade and staging/rollback protection.
- Gemini brain context, music input, note arrays and displayed metadata are bounded/validated.
- AudioEngine uses byte-first PCM synthesis, bounded note/sample budgets, finite positive frequency checks, lifecycle-safe TTS/AudioTrack cleanup, chunked cancellable WAV export and a JVM-testable PCM/WAV helper. Empty melody retains the existing empty-output contract.
- Gitleaks configuration contains a narrowly scoped historical allowlist for two old non-secret test fixture strings only: exact values, exact test path and exact historical commit. Current fixtures use deterministic values; default Gitleaks rules remain enabled.

### Exact-head CI evidence
- Android CI [run 52799880972](https://github.com/bowoheru37-crypto/ForPrompt/actions/runs/52799880972) is for exact source SHA `d1f95562225ebc178e8c103796f6ca49911ae290`.
  - Static secret/Android permission policy: PASS.
  - Unit and Robolectric tests: PASS; report artifact ID `18261546432`.
  - Android lint: PASS.
  - Ephemeral debug keystore: PASS.
  - Debug APK assembly: PASS; artifact ID `18261551915` (32,123,966 bytes).
  - Release signing fail-closed without signing secrets: PASS.
  - Debug APK upload and KVM setup: PASS.
  - API 35 instrumented tests: **IN PROGRESS at this checkpoint; not counted as pass**.
  - Firestore security rules emulator job: PASS.
- Security CI [run 52799881628](https://github.com/bowoheru37-crypto/ForPrompt/actions/runs/52799881628) on the same exact source SHA: **all jobs PASS** — full-history Gitleaks, MobSF Kotlin/XML SAST baseline, npm and Gradle lock reproducibility, and OSV. OSV output explicitly reports **No issues found**. Firestore rules emulator validation in the associated workflow also passed.
- Earlier failures remain in history and are not erased:
  - Run #52798978436: unit/Robolectric failed due Robolectric SDK-37 initialization in the new Android-dependent helper test and an empty-melody compatibility regression. Corrected by moving helper logic to the JVM-only PCM synthesizer and restoring empty-output behavior.
  - Main run #52792769533: unresolved generated Firebase resource `default_web_client_id`; root cause and no-config-safe correction recorded above.
  - Historical Gitleaks finding was due to two high-entropy test-only fixture strings in commit `90c12f2...`; values were replaced and only those exact historical entries narrowly allowlisted. Current exact-head full-history scan passes.

### Acceptance gates still open
- Physical itel A70-class acceptance and profiling: cold/warm startup, low-RAM pressure/GC, frame jank, ANR/FC, thermals/battery, storage pressure, process-death recovery and accessibility.
- API 24/25 runtime compatibility tests and execution of all four Maestro journeys on emulator/device.
- Live non-production Firebase Auth/App Check/Firestore E2E, account switching/listener teardown, offline replay and cross-entity conflict/recovery.
- Full adversarial DNS rebinding/redirect/metadata tests and archive ZIP-bomb, disk-full, interrupted extraction, rollback, concurrency and path/symlink matrix.
- Vault key-loss/restore, deletion-failure and full recovery matrix beyond the new rotation/isolation test.
- Manual review of remaining MobSF findings; license and dependency provenance review; broader dead-code/duplicate-responsibility review.
- Production application identity, externally signed release build and release channel acceptance.
- Branch protection / required-check governance. Main currently reports unprotected; detailed protection configuration could not be read with the available GitHub permission. No protection settings were changed.

**Disposition:** keep Issue #1 open. Current source CI is not fully green until API 35 instrumented tests finish successfully. Hosted API 35/emulator validation does not prove physical itel A70 acceptance or live Firebase production readiness. Do not promote integration to main without all remaining evidence and explicit owner authorization.


## Latest verified status — 2026-12-30

- Integration source SHA: `3d0ff5aa08a77d11f23d1f568b81b34b09141655`; main SHA: `ffe58302e0efd9139029c04d5ac4bb5ade87f076`; integration is **246 ahead / 0 behind** main.
- Android CI [52804408005](https://github.com/bowoheru37-crypto/ForPrompt/actions/runs/52804408005): **PASS** on exact source SHA — 121/121 unit/Robolectric tests, lint, debug APK, fail-closed release-signing guard, API 35 instrumented tests and Firestore rules emulator.
- Security [52804408650](https://github.com/bowoheru37-crypto/ForPrompt/actions/runs/52804408650): **PASS** on the same SHA — Gitleaks full history, MobSF SAST high-severity gate, lock reproducibility and OSV (No issues found).
- PR #3 reconciled main into integration only. Main was not changed. Issue #1 remains open as the master acceptance tracker; no open PRs.
- Hosted CI does not prove physical itel A70 performance, API 24/25 execution, live Firebase E2E, complete adversarial archive/vault recovery, production signing or branch protection. Do not promote to main until these gates are evidenced and explicitly authorized.
- Detailed evidence and SAST triage: `WORKLOG.md` and `docs/audits/STAGE_3_CURRENT_STATE_AND_OPEN_SOURCE_REVIEW.md`.


## Superseding live checkpoint — 2026-12-31

This checkpoint supersedes older current-head, PR-inventory and CI-status statements above. Historical snapshots remain intact.

### Branch reconciliation
- Production/default `main`: `ffe58302e0efd9139029c04d5ac4bb5ade87f076` (unchanged).
- Active work branch: `integration/forprompt-comprehensive-audit`.
- Latest compare before this documentation-only update: **252 ahead / 0 behind**; merge base = main HEAD.
- PR #3 (main -> integration) is merged with merge commit `448060980774ea3a73f12f4d99e1ad0993d9b3e2`; PR #2 is also merged into integration. Neither promoted integration to production.
- Only two branches exist. Issue #1 is the only open issue; no open PRs. No force-push, history rewrite, branch deletion, or main update.

### Runtime defect and correction
- Android CI #210 failed one of 123 unit tests on source SHA `d1457664c634cd060016830e895f2910d57f8a7f`: Python-Lite f-string overflow regression at `InterpreterResourceSafetyTest.kt:97`.
- Root cause: Python string multiplication silently capped repetition count at 500, preventing the test from exercising the intended 16,000-character boundary.
- Corrected with pre-allocation budget validation that avoids integer multiplication overflow, preserves exact-limit behavior, and rejects oversized repetition.
- Added a regression test accepting exactly 16,000 characters and rejecting 16,001.
- Fix commits: `83556ae2e2eb13acc3d6fd1b1d757aef9da60b6e`; test commit: `3d98d53c73d1e4c5d637e3a19809c348af80b6fe`.

### Exact-head CI status — pending
- Android CI #213: [run 52808713326](https://github.com/bowoheru37-crypto/ForPrompt/actions/runs/52808713326), exact SHA `3d98d53c73d1e4c5d637e3a19809c348af80b6fe`. Firestore rules job passed; Android unit/Robolectric job was still running at this checkpoint.
- Security CI #50: [run 52808713858](https://github.com/bowoheru37-crypto/ForPrompt/actions/runs/52808713858), same exact SHA. Gitleaks and MobSF SAST jobs passed; dependency-lock reproducibility was still running.
- These are not full-workflow passes until all jobs complete successfully.
- Earlier Android CI #210 failure remains in history. Android CI #208 and Security CI #46 passed on exact SHA `3d0ff5aa...`, but do not validate the newer correction.

### Acceptance gates still open
Physical itel A70 profiling; API 24/25 and complete Maestro journeys; configured non-production Firebase Auth/App Check/Firestore E2E and account switching; adversarial DNS/archive/disk-full/rollback/concurrency matrix; vault restore/key-loss/deletion-failure; residual SAST/manual license and provenance review; final dead-code/duplicate-responsibility audit; production signing identity and branch-protection/required-check governance.

**Disposition:** keep Issue #1 open. Do not promote integration to main. Record final CI outcomes against exact SHA `3d98d53...` when available. Hosted emulator CI does not prove physical-device acceptance or live Firebase readiness.


### CI status correction — 2026-12-31
- Security CI #50 [run 52808713858](https://github.com/bowoheru37-crypto/ForPrompt/actions/runs/52808713858) has now completed **SUCCESS** on exact SHA `3d98d53c73d1e4c5d637e3a19809c348af80b6fe`. Full-history Gitleaks, MobSF SAST, npm/Gradle lock reproducibility, Firestore emulator validation and OSV all passed.
- Android CI #213 [run 52808713326](https://github.com/bowoheru37-crypto/ForPrompt/actions/runs/52808713326) remains **IN PROGRESS** in `:app:testDebugUnitTest`; no Android PASS is claimed yet.


### Android CI progress correction — 2026-12-31
- In Android CI #213 on exact source SHA `3d98d53c73d1e4c5d637e3a19809c348af80b6fe`, `:app:testDebugUnitTest` completed **SUCCESS** and the test report artifact upload succeeded.
- Android lint was running at this checkpoint. Debug APK assembly, release signing guard, and API 35 instrumented tests remain pending; therefore the Android workflow is not yet a full PASS.
- Security CI #50 remains fully successful on the same exact source SHA.


## Mobile game-engine foundation

Forge Studio is an Android-first project generator and workspace app, not yet a complete AAA 3D game engine. A mobile-first foundation package is being introduced at app/src/main/java/com/example/data/game/WorldRuntimeFoundation.kt: 1 km world cells, guarded origin-relative coordinates, Q16.16 arithmetic, bounded fixed-step simulation time, seeded procedural randomness, device-aware worker/queue policy and managed-heap budget accounting.

These are foundations, not a complete physics solver, scheduler, allocator, renderer, asset streamer, NPC system, multiplayer server or telemetry pipeline. System-by-system status, architectural boundaries, upstream adoption review and acceptance gates are tracked in [the game-engine roadmap](docs/game-engine/ENGINE_ARCHITECTURE_ROADMAP.md).


### Latest exact-head validation — 2026-12-31 06:18 WIB
- Integration source HEAD validated: `93a82a5396ce53d4ae7c60c4a357a633b7fc08df`.
- [Android CI](https://github.com/bowoheru37-crypto/ForPrompt/actions/runs/52851430267): **SUCCESS** — 146 unit/Robolectric tests passed (0 failures/errors/skips), lint, debug APK, fail-closed release-signing guard, API 35 instrumented tests and Firestore emulator rules passed.
- [Security CI](https://github.com/bowoheru37-crypto/ForPrompt/actions/runs/52851430929): **SUCCESS** — full-history Gitleaks, MobSFScan SAST baseline, reproducible committed npm/Gradle locks and OSV all passed. OSV reports no issues found with fail-on-vulnerability enabled.
- The tested code includes corrected origin rebasing and the glob dependency remediation. This is hosted CI evidence, not physical-device or production acceptance.
- Integration remains **299 commits ahead / 0 behind** `main`; main is unchanged. Keep Issue #1 open. Physical itel A70 profiling, API 24/25 + Maestro, live Firebase E2E, expanded adversarial/archive/vault tests, manual SAST/license/provenance review and release/governance evidence remain outstanding. Do not promote to main yet.
- Detailed evidence and the remaining acceptance checklist are in [WORKLOG.md](WORKLOG.md) and [Issue #1](https://github.com/bowoheru37-crypto/ForPrompt/issues/1).


## Latest verified repository checkpoint — 2026-12-31

- Active work: [`integration/forprompt-comprehensive-audit`](https://github.com/bowoheru37-crypto/ForPrompt/tree/integration/forprompt-comprehensive-audit), HEAD `9032fc2b3948ba135796fa40223ac070bbe02956`; [`main`](https://github.com/bowoheru37-crypto/ForPrompt/tree/main) remains `ffe58302e0efd9139029c04d5ac4bb5ade87f076`.
- Integration is **301 commits ahead / 0 behind** main. No open PRs; Issue #1 remains the master acceptance tracker. Both branches currently report unprotected.
- Android and Security workflows passed on source SHA `93a82a5396ce53d4ae7c60c4a357a633b7fc08df` (146/146 unit/Robolectric tests; lint, API 35 instrumentation, Firestore, Gitleaks, MobSFScan baseline, lock reproducibility and OSV passed). The two commits after that SHA changed only README and WORKLOG; workflows ignore Markdown-only pushes. This is not an exact-documentation-HEAD workflow run.
- Physical itel A70 performance acceptance, API 24/25 + Maestro, live Firebase E2E, extended adversarial/archive/vault matrices, manual SAST/license/provenance review and release/governance controls remain open. Do not promote to main yet.
- See [WORKLOG.md](WORKLOG.md), [Stage 3 audit](docs/audits/STAGE_3_CURRENT_STATE_AND_OPEN_SOURCE_REVIEW.md), and [Issue #1](https://github.com/bowoheru37-crypto/ForPrompt/issues/1) for evidence and the remaining acceptance checklist.


## Superseding live repository checkpoint — 2026-12-31 07:41 WIB

- Live integration HEAD: `da9ae8daf03bcab25c79637d5525c8e683a55860`; `main`: `ffe58302e0efd9139029c04d5ac4bb5ade87f076` (unchanged).
- GitHub compare: integration is **304 commits ahead / 0 behind** main; merge base is main HEAD. No main-only commits need reconciliation.
- The five commits after the last validated source SHA `93a82a5396ce53d4ae7c60c4a357a633b7fc08df` are documentation-only (README, WORKLOG, Stage 3 audit). No application source, tests, dependencies, or workflow files changed after the tested source SHA.
- Android CI [run #237](https://github.com/bowoheru37-crypto/ForPrompt/actions/runs/52851430267) and Security CI [run #73](https://github.com/bowoheru37-crypto/ForPrompt/actions/runs/52851430929) both completed **SUCCESS** on exact source SHA `93a82a5396ce53d4ae7c60c4a357a633b7fc08df`. Android: 146 unit/Robolectric tests, 0 failures/errors/skips, lint, debug APK, fail-closed release-signing guard, API 35 instrumentation and Firestore emulator tests passed. Security: full-history Gitleaks, MobSFScan SAST baseline, npm/Gradle lock reproducibility and OSV passed; OSV reported no issues with fail-on-vulnerability enabled.
- Branch inventory: only `main` and `integration/forprompt-comprehensive-audit`; both report `protected=false`. Open inventory: Issue #1 only; no open PRs. Existing merged PR history is preserved.
- Automated CI is green for the exact source SHA, not for the later Markdown-only HEAD. No physical itel A70 telemetry, live Firebase acceptance, API 24/25 full journey, complete adversarial/archive/vault matrix, residual manual SAST/license/provenance review, production identity/signing or branch-governance proof is claimed.
- Keep Issue #1 open and do not promote to `main`. No force-push, history rewrite, branch deletion, source-file deletion or production promotion was performed.


## Provider routing implementation — 2026-12-31
- Implemented bounded OpenAI-compatible text/chat completions through the selected enabled provider profile on the integration branch. Credentials remain in the device Keystore vault until sent to the chosen endpoint; remote endpoints are HTTPS-only, local Ollama remains loopback-only, and redirects are disabled.
- Studio, text chat, Web/Game, Codex, Skills, storyboard/TTS text and runtime code-fix use the chosen provider. Attachments, image/audio/video/music and Search mode remain Firebase AI Logic capabilities. Custom-provider completions currently return a completed response rather than token streaming.
- Regression tests were added. Exact-source Android CI #245 and Security CI #81 on source SHA `c3396f5321ed93e0c8553940e02d363c3688eeb7` are not yet fully green; see [WORKLOG](WORKLOG.md) and [Issue #1](https://github.com/bowoheru37-crypto/ForPrompt/issues/1). Keep main unchanged until validation and remaining device/live-provider acceptance finish.


### CI correction — provider routing (2026-12-31)
Android CI #245 found a Kotlin return-type mismatch at the new provider transport boundary (`Result<String>` vs declared `String`). The boundary now unwraps the cancellation-preserving result with `getOrThrow()` in commit `8ec19837e91380c8aac007143a599edccab43db2`. Android CI #246 and Security CI #82 are queued on that exact SHA; no new PASS is claimed yet.


### Test-runner reconciliation — 2026-12-31
The provider protocol test suite now uses `RobolectricTestRunner` explicitly because it exercises Android `org.json` classes (commit `e78a905098aa906d88513561073b823674f25f33`). Android CI #246 was superseded/cancelled while its unit-test step was running and is not counted as a pass or failure. Android CI #247 and Security CI #83 are queued on exact test/source SHA `e78a905098aa906d88513561073b823674f25f33`; validation remains pending.


### Security hardening and dependency remediation — 2026-12-31
- Custom-provider credentials now use SHA-256 slots derived from stable connector IDs rather than normalized display names. Owner-scoped persistent collision markers prevent ambiguous legacy name-derived keys from being silently reassigned; instrumented coverage verifies persistence and account isolation.
- npm override and committed lockfile now resolve `glob@15.0.20`, `minimatch@11.0.31`, and `path-scurry@4.1.8`. The lock was generated with Node 24 and `npm ci` passed in the temporary refresh workflow; that workflow has been removed after importing the lockfile.
- Android CI #263 and Security CI #99 are validating exact source SHA `57dad03284cc3ed9283094f272a96dc2f3facc78`; results are pending. Do not infer PASS until both workflows complete.


### Android CI correction — 2026-12-31
Android CI #264 found an operator-precedence compile error in two Boolean Pair expressions used by provider credential cleanup. Both operands are now parenthesized explicitly in `ForgeViewModel.kt` (commit `5e189086551ca21a7e6d92542ffff9f157feddf7`). Android CI #265 and Security CI #101 are queued on that exact SHA. Security CI #100 passed (including OSV) on prior source SHA `5cbed660c5bd1114e2576268858f3994e8bb5b5c`; do not treat that as validation of the final code correction.


### Exact-source security validation — 2026-12-31
Security CI #101 passed on source SHA `5e189086551ca21a7e6d92542ffff9f157feddf7`: npm/Gradle lock reproducibility, Firestore rules, full-history Gitleaks, MobSFScan/SAST and OSV all succeeded. Android CI #265 is still running unit/Robolectric; lint, APK, signing guard and API 35 instrumentation have not completed yet. See [WORKLOG](WORKLOG.md) and [Issue #1](https://github.com/bowoheru37-crypto/ForPrompt/issues/1).


### Android unit/Robolectric result — 2026-12-31
Android CI #265 has completed the unit/Robolectric task with **154 tests, 0 failures, 0 errors, 0 skipped** (25 suites), including ProviderChatProtocolTest 5/5 and ProviderCredentialIdTest 3/3. Android lint is still running; APK, signing guard and API 35 instrumented tests remain pending. Security CI #101 is fully PASS on the same source SHA.


### Android build checkpoint — 2026-12-31
On exact source SHA `5e189086551ca21a7e6d92542ffff9f157feddf7`, Android CI #265 has passed 154/154 unit/Robolectric tests, lint, debug APK assembly/upload, fail-closed release-signing guard and API 35 emulator/KVM setup. The instrumented API 35 test step remains in progress; it is not yet counted as a pass. Security CI #101 passed all checks including OSV on the same SHA. Integration is 367 ahead / 0 behind main; main unchanged. See [WORKLOG](WORKLOG.md) and [Issue #1](https://github.com/bowoheru37-crypto/ForPrompt/issues/1).


### GenQ reference audit — 2026-12-31
GenQ was reviewed as a read-only technology reference. Its React/TypeScript/Three.js browser implementations are not copied into the Kotlin Android app. Compatible design concepts (bounded local context, deterministic generation, device-aware budgets and resource ceilings) are mapped to existing ForPrompt components. No new files, constructors, variables or functions were introduced by this audit. Android CI #265 and Security CI #101 passed on exact source SHA `5e189086551ca21a7e6d92542ffff9f157feddf7`; later integration commits in this checkpoint are documentation-only. See [Stage 3 audit](docs/audits/STAGE_3_CURRENT_STATE_AND_OPEN_SOURCE_REVIEW.md) and [WORKLOG](WORKLOG.md). Physical-device, live Firebase, API 24/25, extended adversarial and release-governance acceptance remains open; keep Issue #1 open and do not promote to main.

 
### Vault rotation and minimum API follow-up — 2026-12-31
The existing vault rotation path now uses UUID-based candidate key aliases instead of millisecond timestamps, and its existing instrumented test covers two immediate rotations while preserving owner isolation. The existing Android CI workflow now includes API 24 and API 25 emulator instrumentation alongside API 35. Exact SHA `978d063f94d9c332cfcadb932228b962445b5686` is under validation; Firestore passed, other Android jobs were in progress and Security CI was pending at the checkpoint. See [WORKLOG](WORKLOG.md) and the [Stage 3 audit](docs/audits/STAGE_3_CURRENT_STATE_AND_OPEN_SOURCE_REVIEW.md). This is not physical itel A70 performance validation.


### Connected-repository technology audit — 2026-12-31
The connected GitHub inventory surfaced 18 repositories, plus the external references GenQ and Wan2.2. MungilEngine, GenQ, QEngine, T3d-Engine, DevMber and LiteMber were evaluated for compatibility; no duplicate engine, ECS, renderer, model store or provider registry was imported. Wan2.2 is a server-side Python/PyTorch video model (TI2V-5B examples require at least 24 GB GPU VRAM; A14B examples require 80 GB), not an on-device Android dependency. Wan2.2 repository/model licensing is stated as Apache 2.0; MungilEngine and GenQ had no root license/notice file in the inspected tree, so no source was copied from them.

ForPrompt runtime input handling now rejects oversized source/stdin/probe values instead of silently truncating them, preserves the previous editor draft on rejected input, and tests the limits through the existing Robolectric test. API 24/25 workflow jobs now create their own ephemeral debug keystore; Android CI #275 and Security CI #111 are validating source SHA `02507192ee1ef39b91de9f1ba1a943a23082fc8a`. See [WORKLOG](WORKLOG.md) and the [Stage 3 audit](docs/audits/STAGE_3_CURRENT_STATE_AND_OPEN_SOURCE_REVIEW.md). Physical itel A70 acceptance and remaining live-service/security gates are still open.


### Runtime input integrity and exact-HEAD checkpoint — 2026-12-31
Runtime and Codex now reject oversized source, stdin and JS probes without silent truncation. Direct Codex project/file/text/clone import paths preserve the current draft when source exceeds its 100,000-character limit. Existing regression coverage was extended without creating a new test method or file. API24/25 CI jobs each generate their own ephemeral debug keystore to match the existing Android debug signing contract. Current validation SHA: `69859c2ffe291512bf8dddab23b8216fd2ded9c0`; Android CI #276 is pending and Security CI #112 is queued. No PASS is claimed until both finish. See [WORKLOG](WORKLOG.md) and the [Stage 3 audit](docs/audits/STAGE_3_CURRENT_STATE_AND_OPEN_SOURCE_REVIEW.md).


### Android-native local GGUF candidate
`tensai-app/llama.kt` was evaluated as an external Apache-2.0 Kotlin/JNI GGUF inference candidate. It requires NDK r27+, JDK21, Android 10+ (minSdk29) and arm64-v8a; ForPrompt currently targets minSdk24 and has no corresponding native module. It is therefore documented as a future optional compatibility spike, not added as a dependency or native binary. See the [Stage 3 audit](docs/audits/STAGE_3_CURRENT_STATE_AND_OPEN_SOURCE_REVIEW.md).


## 2026-12-31 — Security CI exact-source PASS; Android build pending
- Security CI #112 [run 52882789655](https://github.com/bowoheru37-crypto/ForPrompt/actions/runs/52882789655) completed **SUCCESS** on exact source/test SHA `69859c2ffe291512bf8dddab23b8216fd2ded9c0`.
- All Security jobs passed: committed npm dependency graph installation, Firestore security-rules emulator, Gradle dependency-lock reproducibility, full-history Gitleaks, MobSFScan Android Kotlin/XML baseline and triage, and OSV dependency scan.
- Android CI #276 [run 52882789450](https://github.com/bowoheru37-crypto/ForPrompt/actions/runs/52882789450) remains **QUEUED** for the same source SHA; GitHub reports no jobs yet. No Android PASS is claimed for this final SHA. Prior Android #268 API24/25 failure on SHA `978d063...` was the missing per-matrix debug keystore; fix is present in the current workflow. The rerun's API24/25 acceptance remains pending until #276 starts and completes.
- The three documentation updates after source SHA `69859c2...` change only README, WORKLOG and Stage 3 audit. No application source, tests, workflow or dependency changed after the tested source SHA.
- Brain memory audit: the existing `BrainContextBuilder` already frames entries as untrusted JSON, bounds context to 12 items / 4,800 chars, ignores disabled/blank rows, normalizes categories, deduplicates stable IDs and avoids cutting UTF-16 surrogate pairs. Existing prompt-safety tests cover injection framing, disabled entries, duplicate IDs, category fallback and budget limits. Ranking/relevance and full cross-account retrieval isolation remain separate acceptance items; no parallel memory store was introduced.
- Additional external candidate: `tensai-app/llama.kt` is Apache-2.0 and has a passing Native CI on its main SHA `4477b48f17f4d5e905f9dab6f9a20b6e5504d178`; it requires NDK r27+, JDK 21, minSdk 29 and arm64-v8a only. ForPrompt remains minSdk 24 and has no JNI/NDK GGUF module, so it was documented as a candidate rather than added as a dependency. Published Dimensity 900 benchmarks are not treated as itel A70 evidence.
- Current documentation HEAD after these ledger commits: README, WORKLOG and Stage 3 audit only; current integration compare remains 399 ahead / 0 behind main. Keep Issue #1 open and do not promote to main until Android CI and remaining device/live-service/release acceptance is complete.


## 2026-12-31 — Generated output and multi-step Skills memory ceiling
- Follow-up low-memory audit found generated HTML and unified-forge output are accumulated by the existing `BoundedTextAccumulator` (256 KiB default) but can then be copied into Codex/Workspace fields capped at 100,000 characters. Multi-step Skills appends each bounded model response to one aggregate `StringBuilder`; without an aggregate check, many steps could exceed the editor/storage cap and increase retained memory.
- Existing `ForgeViewModel` methods now reject Unified Forge output and generated HTML above 100,000 characters before save/Codex transfer. The existing Skills pipeline rejects user input above 100,000, rejects any single output above 100,000 and prevents accumulated step logs from exceeding 100,000 before append/save. Existing project/editor data is preserved on rejection.
- No new source file, class, constructor, variable, constant, function, or test method was added. Changes are within the pre-existing `ForgeViewModel`.
- Latest source SHA after this follow-up: `0b340bf01b746b09ef45c1411ddce8891375b1eb`.
- Android CI #277: https://github.com/bowoheru37-crypto/ForPrompt/actions/runs/52883514385 — pending; Security CI #113: https://github.com/bowoheru37-crypto/ForPrompt/actions/runs/52883514747 — queued.
- Android CI #276 on previous source SHA `69859c2...` has not completed: API24/API25 jobs were cancelled when new source was pushed; Firestore passed, Android unit/Robolectric was still running. It cannot be counted as final acceptance. Security CI #112 passed on `69859c2...`, but #113 must validate the newest output-cap change.
- Continue to keep Issue #1 open and do not promote to main pending exact-source CI and external device/live acceptance.


### External technology shortlist and license boundaries
Reviewed MIT `llama.cpp` and Godot, Apache-2.0 `llama.kt`, Diffusers and Wan2.2, GPL-3.0 ComfyUI, and FFmpeg's LGPL/GPL build variants as reference candidates. No external source, model weight, native binary, package or submodule was imported. The Android GGUF binding requires minSdk29/JDK21/NDK r27+/arm64 while ForPrompt remains minSdk24/JDK17; it is documented as a future spike only. ComfyUI and FFmpeg require build/distribution license review before bundling. MungilEngine issue #110 remains a separate open production-security blocker. Full selection rationale is in the [Stage 3 audit](docs/audits/STAGE_3_CURRENT_STATE_AND_OPEN_SOURCE_REVIEW.md).


### License provenance clarification
MungilEngine has no root project `LICENSE` in the inspected tree, but does include third-party MIT notices for llama.cpp and Open Generative AI; those notices do not license the whole repository. DevMber exposes Apache-2.0; GenQ/T3d-Engine/LiteMber/Mungil-Engine-v had no root license file in the inspected tree. External reference licenses are recorded separately in the [Stage 3 audit](docs/audits/STAGE_3_CURRENT_STATE_AND_OPEN_SOURCE_REVIEW.md). No external code or binary has been copied into ForPrompt.


## 2026-12-31 — Security CI #113 exact-source PASS; Android CI #277 running
- Security CI #113 [run 52883514747](https://github.com/bowoheru37-crypto/ForPrompt/actions/runs/52883514747) completed **SUCCESS** on exact source SHA `0b340bf01b746b09ef45c1411ddce8891375b1eb`.
- All four Security jobs passed: full-history Gitleaks, Android Kotlin/XML MobSFScan baseline and task-hijacking triage, npm + Firestore + Gradle lock reproducibility, and OSV scan.
- Android CI #277 [run 52883514385](https://github.com/bowoheru37-crypto/ForPrompt/actions/runs/52883514385) on the same SHA remains **IN PROGRESS**. Firestore rules emulator passed. API 24 and API 25 emulator jobs completed setup and ephemeral debug-keystore creation and are still running instrumented tests. Android build/unit/Robolectric is still running; lint/APK/signing/API35 remain pending behind that task. No final Android PASS is claimed.
- The three latest commits after the validated source SHA modify only README, WORKLOG and Stage 3 audit. Git compare from source SHA to current branch reports only those three existing Markdown files; zero added files.
- Source test scope: engine over-limit input behavior is covered by the existing Robolectric test method. The later UI/ViewModel import and aggregate generator/Skills guards compile under Android CI but do not yet have dedicated ViewModel-level behavioral assertions; those remain subject to CI and follow-up UI journey validation.
- Keep Issue #1 open; do not promote to main pending completion of Android CI and physical/live acceptance.


### Superseding CI and repository status — 2026-12-31
The earlier status above that described API 24/25 emulator jobs as still running is superseded by this checkpoint.

- Validated application/source SHA: `0b340bf01b746b09ef45c1411ddce8891375b1eb`.
- Android CI #277 (run [52883514385](https://github.com/bowoheru37-crypto/ForPrompt/actions/runs/52883514385)), attempt 4: API 24 passed (10 instrumented tests); API 25 passed (10/10, 0 skipped, 0 failed); Firestore rules emulator passed. The Android build/unit/Robolectric job `163836213960` is still running at this checkpoint. Lint, debug APK, fail-closed release-signing guard and API 35 instrumentation have not yet completed; do not call the full Android workflow green.
- Security CI #113 (run [52883514747](https://github.com/bowoheru37-crypto/ForPrompt/actions/runs/52883514747)) passed on the same source SHA: full-history Gitleaks, MobSFScan baseline/triage, dependency-lock reproducibility and OSV.
- Commits after the validated source SHA are documentation-only; source/test files have not changed. The current integration branch remains ahead of main with zero behind; main remains unchanged. Latest compare: **421 ahead / 0 behind**, merge base `ffe58302e0efd9139029c04d5ac4bb5ade87f076` (main).
- Issue #1 remains the only open issue; there are no open PRs. No releases are published. Repository rulesets list is empty and branch-protection detail could not be read (HTTP 403); required checks/governance remain unverified.
- Keep Issue #1 open. Physical itel A70 telemetry, Maestro journeys, live non-production Firebase/account-isolation/replay, adversarial endpoint/archive/vault matrices, residual manual SAST/provenance/dead-code review and production signing/governance remain outstanding. Hosted emulator results do not establish physical-device or production acceptance.

See [WORKLOG](WORKLOG.md), [Stage 3 audit](docs/audits/STAGE_3_CURRENT_STATE_AND_OPEN_SOURCE_REVIEW.md), [itel A70 field evidence](docs/evidence/ITEL_A70_OFFLINE_FIELD_TEST.md) and [Issue #1](https://github.com/bowoheru37-crypto/ForPrompt/issues/1).


### Debug backup and Robolectric boundary remediation — 2026-12-31
- Android CI #277 attempt 4 was cancelled at the 20-minute job timeout while executing unit/Robolectric tests. API24, API25 (10/10) and Firestore emulator jobs passed; lint, APK, signing guard and API35 did not run. The full workflow is not accepted as green.
- Corrected the Robolectric probe guard assertion from 4,001 (below the 4,096-character limit) to 4,097 (limit + 1), so the test rejects before invoking WebView. Exact-source confirmation is pending.
- Debug App Check tokens are stored in a dynamically named SharedPreferences file. Debug-only overlays now disable application backup and exclude the entire SharedPreferences domain from legacy backup, Android 12+ cloud backup and device transfer. Existing cloned-repo and Room policy remains; the main/release manifest and backup resources are untouched.
- Existing `BackupPolicyTest` verifies these debug rules and the merged debug backup flag. Fresh Android and Security CI on the new source commit are required before accepting the fix.
- Issue #1 remains open. See [WORKLOG](WORKLOG.md), [Stage 3 audit](docs/audits/STAGE_3_CURRENT_STATE_AND_OPEN_SOURCE_REVIEW.md) and [Issue #1](https://github.com/bowoheru37-crypto/ForPrompt).


## Regression coverage restoration — 2026-12-31
- The preceding exact source commit `7e13d42d31478d4da9bae8d06c419486726610e1` passed Android CI #278 and Security CI #114 in full:
  - Unit/Robolectric: **155 tests; 0 failures, 0 errors, 0 skipped**.
  - API24 and API25: **10/10 tests each**; API35: **10/10** by final job log; no failed/skipped instrumented tests.
  - Android lint, debug APK assembly/upload, release signing fail-closed guard, Firestore rules emulator passed.
  - Security: Gitleaks, MobSFScan, dependency-lock reproducibility and OSV passed.
- Comparison against legacy test classes showed several tests had been consolidated, but specific assertions were missing. The follow-up atomic change restores only the missing behavior in canonical existing suites:
  1. Archive entry compression-ratio boundary uses quotient/remainder arithmetic, preventing integer truncation at fractional limits.
  2. WAT assembler deduplicates identical function signatures, parses signed/unsigned decimal and hexadecimal i32 constants, and rejects unsupported parameter/result/local/block types, invalid constants, blank exports and malformed nesting. Regression coverage includes WAT/WASM headers and JS/WASM input limits.
  3. Firestore model update maps must not mutate `userId` or `createdAt`; Connector kind is immutable.
  4. Gemini music-score JSON parsing is isolated as a deterministic test seam, filters invalid/non-finite frequencies, clamps bpm/frequencies, caps note count, and restores safe defaults for whitespace fields.
  5. Visual Lexicon blank-scene prompt formatting, low-tier and tight character budget are tested again.
- The older duplicate test classes were not copied back. New assertions were added to `ForgeCoreUnitTest`, `GitHubRepoClonerPolicyTest`, `GeminiServicePromptSafetyTest`, and the existing Robolectric suite; no new test harness or module was introduced.
- The follow-up commit and all tests require a fresh exact-HEAD Android and Security workflow before acceptance. Issue #1 remains open until the remaining live/device/governance gates are proven.

### Test coverage follow-up — 2026-12-31
The integration test suite now restores focused regression cases for ZIP compression-ratio precision, WAT/WASM validation and signature deduplication, immutable Firestore update fields, pure Gemini music-score parsing and Visual Lexicon blank-scene formatting. The prior baseline was fully green on Android CI #278 / Security CI #114; the follow-up commit is pending exact-source validation.


## Fail-fast sandbox validation seam — 2026-12-31
- The coverage-restoration commit introduced tests for WASM header/size and JavaScript source/stdin/probe bounds. Source inspection found those budgets were private inline checks, not a reusable validator API. This follow-up exposes only the existing constants as `internal`, adds pure `validateWasmBinary` and `validateJsInputs` contract helpers, and makes runtime execution consume those same helpers. This removes test/runtime divergence and rejects malformed WASM before constructing a WebView.
- WASM checks now validate 8-byte minimum size, 4 MiB maximum, exact magic and version-1 header. JS guard messages and the established 64 KiB/16 KiB/4 KiB bounds remain unchanged.
- Corrected the music-score ABC default to use actual newline characters; added a regression assertion so the fallback is display/notation-ready.
- Android CI #279 / run `52924424587` and Security CI #115 / run `52924424928` were started on parent source `46ec478397653c49e77ec09665c29f41eaf68757`. They are superseded by this follow-up atomic source commit; do not accept the intermediate run as validation of the final HEAD. Fresh exact-head CI is required.

### Fail-fast sandbox validation — 2026-12-31
JavaScript and WebAssembly resource budgets now have shared internal validators used by runtime execution and unit tests. Invalid WASM magic/version/size is rejected before WebView allocation. ABC notation fallback output now contains real line breaks. Exact-head Android and Security CI are pending.


## Follow-up static compile correction — 2026-12-31
- A source-level review immediately after commit `4257d4fd80a4bfad39210367a78f894a970f7f8f` found four residual references to the previous local alias `validator` in the new WASM/JS validator test. The alias had been removed while converting to the shared static API. These references are now fully qualified to the actual `JsWasmSandboxRunner` companion object. No runtime logic or resource thresholds changed.
- Android CI #280 / run `52924943816` and Security CI #116 / run `52924944313` were started on the intermediate SHA `4257d4fd...`; these are not the final validation target and must be retained as history. Fresh exact-head Android/Security workflows will validate the correction.


## JUnit runner correction for Android JSON parser regressions — 2026-12-31
- Android CI #281 / run `52925163383` compiled and executed **163 tests**, but two new music parser tests failed with the exact runtime error: `Method optJSONArray in org.json.JSONObject not mocked`. This is an Android framework stub restriction because the tests were placed in the plain JUnit runner, not a production parser defect.
- Moved these two tests into the existing `ExampleRobolectricTest` suite (`@RunWith(RobolectricTestRunner::class)`, SDK 35), which runs the same Android `org.json` implementation used by production. Removed the duplicated parser tests from the JVM-only `GeminiServicePromptSafetyTest`; production parser code is unchanged.
- No new test class, dependency, runner or harness was added. Fresh Android/Security CI is required on this new exact commit. The failed JUnit report and run #281 are retained as history.


## Follow-up test-source syntax and dependency-resolution record — 2026-12-31
- Android CI #282 / run `52925992002` on source `0b407539...`: `:app:compileDebugUnitTestKotlin` failed due to malformed quote escaping in two JSON literals in the new Robolectric music-score parser regression. The failure was syntax at `ExampleRobolectricTest.kt:72-73`; production parser code was not implicated. The literals are now raw Kotlin triple-quoted JSON with interpolation only for the bounded note array. The ABC fallback assertion now checks an actual newline, not the two-character backslash-n sequence.
- API25 emulator job in the same run failed during Gradle plugin resolution before tests: plugin `org.jetbrains.kotlin.plugin.compose:2.4.21` could not be resolved from Google/Maven/Plugin Portal. The identical source/plugin successfully passed API25 in Android CI #278; treat as transient dependency-resolution until retry evidence. No plugin version was changed or dependency check bypassed.
- API24 job status was still in progress at time of this patch; preserve its eventual result. Firestore rules passed; Security CI #118 passed Gitleaks, MobSFScan, lock reproducibility and OSV.
- This source correction is test-only and documentation-only; fresh Android/Security workflows on the new exact HEAD are required. Do not accept #282 as green.


## Current audit disposition — 2026-12-31 (supersedes earlier status snapshots)

The dated branch counts and workflow checkpoints earlier in this README are
historical records. Do not use them as the live repository state. For live
branch HEAD and ahead/behind counts, read the integration branch ref and
WORKLOG.md; a README commit necessarily changes the branch HEAD it describes,
so embedding its own resulting commit SHA would be self-referential.

Latest source-validation target inspected in this audit:
- Source SHA: ca5ae4f8b33968c39cddb6b4385648683dfb7393.
- Android CI run 52942955779: FAILURE. Unit/Robolectric, lint, debug APK,
  release signing guard, Firestore emulator and API24 passed. API25 failed before assertions during emulator split-APK installation (0 tests). API35 instrumented tests passed 10/10; Maestro 5/5 flows could not launch because the application package was not installed. A retry attempt was cancelled; no active retry remains.
- Security CI run 52942955926: SUCCESS on the same source SHA, including
  Gitleaks, MobSFScan, lock reproducibility, Firestore emulator and OSV.
- After this source SHA, the integration branch changed both
  .github/workflows/android-ci.yml (adds a pre-Maestro APK presence/install
  guard) and .maestro/01_navigation_and_hub.yaml (changes the Skills back
  button selector). Neither delta has a workflow run at the latest branch
  HEAD. Do not treat the older run as validation of those changes.
- Issue #1 remains OPEN. No merge or production promotion is authorized.
- The canonical gate ledger is docs/audits/LEDGER.md. See
  [WORKLOG](WORKLOG.md), [Stage 3 audit](docs/audits/STAGE_3_CURRENT_STATE_AND_OPEN_SOURCE_REVIEW.md)
  and [Issue #1](https://github.com/bowoheru37-crypto/ForPrompt/issues/1).

This is not a zero-defect claim and does not establish physical itel A70,
live Firebase, production signing or branch-governance acceptance.


## Superseding audit checkpoint — 2026-12-31 (source SHA 69a9640)

- Live integration ref at documentation refresh: 5eacd970b6285b4d753cebbf37e9a2794d0e4de4; main: ffe58302e0efd9139029c04d5ac4bb5ade87f076; compare: 469 ahead / 0 behind; main is merge base. Main is unchanged.
- Source/workflow SHA under CI: 69a9640eea9a16f5e65344df56a04f233f4808f1. Documentation-only commits follow that source SHA; Android workflow ignores Markdown-only push changes.
- Security run 52949932516: SUCCESS on source SHA 69a9640. Gitleaks full-history, MobSFScan, committed npm/Gradle lock reproducibility and OSV passed; OSV log reports “No issues found”. SARIF artifact 18324060547 (6,882 bytes) contains 39 results across 12 rule IDs. Manual triage is documented in docs/audits/FP-08-MOBSF-MANUAL-TRIAGE.md; allowBackup=true remains a true residual control gap pending complete data inventory and owner policy decision.
- Android run 52949931948: IN PROGRESS at this checkpoint on source SHA 69a9640. Completed evidence: 164 unit/Robolectric tests (0 failures/errors/skips), POSIX APK-install guard test, lint, debug APK assembly, release signing fail-closed guard, Firestore emulator 5/5, API24 10/10 and API25 10/10. API35 instrumented and Maestro remain in progress; do not count them as PASS.
- Artifacts: unit report 18324960209; API24 report 18323123529; API25 report 18324790036; debug APK 18323373237 (32,177,130 bytes; debug only).
- Source changes since prior checkpoint include a portable APK presence/install helper with shell tests and Compose testTagsAsResourceId on the root Scaffold. The exact source SHA is under the above Android run; the previous ca5ae4f8 run is superseded for these checks.
- Added audit/runbook documents: FP-08, FP-10, FP-11, FP-15, FP-16, FP-17 and FP-18, FP-19, FP-20. FP-18/19/20 remain BLOCKED_EXTERNAL. FP-D01..FP-D10 are protected from reimplementation.
- API24/25 are now successful on this run, correcting earlier API25 emulator-install failures. Five Maestro journeys cover core navigation, JS sandbox, Brain/sync, Create tabs and Codex persistence; explicit airplane/offline-network transition remains unproven.
- No source application changes in the documentation-only commits after 69a9640. No merge, force-push, history rewrite, branch/file deletion, GitHub settings change or production signing was performed.
- Issue #1 remains OPEN. Physical itel A70 profiling, live non-production Firebase, production identity/signing/governance, archive/vault adversarial gaps, complete dependency provenance and release shrink remain outstanding.

The current exact-head CI disposition is not fully green until Android run 52949931948 completes successfully. Earlier green runs for other SHAs are not substitutes.


## Superseding live checkpoint — 2026-12-31 (source SHA 6ced4c5)

- Live integration HEAD at this documentation refresh: 4a6249f7926e229f2ecc8ef355f6b185016a2ab5; main HEAD: ffe58302e0efd9139029c04d5ac4bb5ade87f076; compare: 490 ahead / 0 behind. Main is unchanged; open PR count is 0; Issue #1 is the sole open issue.
- Source/test SHA under current CI: 6ced4c56ec05465f2b39307038a44efdcef538a8. Later integration commits are documentation-only ledger/WORKLOG updates; Android push paths-ignore intentionally skips Markdown-only commits. Do not describe this as a CI run on documentation HEAD.
- Android run 52955197233: IN PROGRESS. Completed jobs/steps: unit/Robolectric 164 tests (0 failures/errors/skips; artifact 18325662488), lint PASS, debug APK assembly PASS, signing fail-closed guard PASS, Firestore emulator 5/5, API24 10/10 (job 163954345097), API25 10/10 (job 163954344666). API35 instrumented + Maestro remains in progress. Debug APK artifact 18326531742 is 32,177,123 bytes; debug only.
- Security run 52955197677: SUCCESS on exact source SHA 6ced4c5; Gitleaks full-history, MobSFScan, npm/Gradle lock reproducibility and OSV passed. OSV reports no issues found.
- Previous Android run 52952841863 on source SHA 6e29d90 had API24/25/35 instrumented 10/10 each; Maestro 4/5 passed. The sole failure was the nested Codex JS Sandbox horizontal selector. Screenshot/hierarchy evidence is artifact 18323999660. Explicit toolbar swipe correction is in test-only commit 6ced4c5; current Maestro result is pending.
- New FP-09 inventory: npm lock 646 packages, 645 license fields present, fuzzy@0.1.3 missing; Gradle lock 547 coordinates with no embedded license/source metadata. See docs/audits/FP-09-DEPENDENCY-LICENSE-PROVENANCE.md. FP-09 remains OPEN.
- FP-D01..FP-D10 are DONE_VERIFIED on their current-scope evidence; no implementation was repeated. FP-05 is DONE_VERIFIED. FP-06/07/08/09/10/11/12/13/14/15/16/17 remain OPEN. FP-18/19/20 remain BLOCKED_EXTERNAL.
- FP-18 has 10 user-supplied itel A70 screenshots catalogued in docs/evidence/ITEL_A70_OFFLINE_FIELD_TEST.md; they document functional observations, not PSS/GC/jank/ANR/OOM/thermal/battery profiling. FP-19 live non-production Firebase and FP-20 production identity/signing/GitHub governance/distribution still lack owner-controlled evidence.
- Current Maestro journeys still lack an explicit airplane-mode network toggle and process-kill proof. After the current Android run completes, add the narrow offline/process-death journey; do not change app source unless a failing assertion proves a defect.
- No local Git clone, local Android SDK/emulator, physical device access, live Firebase non-production connector or production signing secret is available in this workspace. Remote GitHub content commits and Issue #1 comments are available. Branch protection read returned no authorized data; no settings were changed.
- No merge, PR creation, risk acceptance, force-push, history rewrite, branch/file deletion or production release was performed. Issue #1 remains OPEN.

This README/Stage3 checkpoint is a snapshot of the source validation SHA and live branch refs at the time stated above. Re-fetch live refs before any release decision.


## Superseding verified status — 2027-01-01

- Active audit branch: `integration/forprompt-comprehensive-audit`; live HEAD at this checkpoint: `ac2e247516a1cca11bf8acd9891db394f7092e92`. `main` remains `ffe58302e0efd9139029c04d5ac4bb5ade87f076`; integration is 542 commits ahead / 0 behind, with main as merge base. No merge or promotion was performed.
- Android CI run [53006703169](https://github.com/bowoheru37-crypto/ForPrompt/actions/runs/53006703169), attempt 2, completed SUCCESS on application/test SHA `1e44b60016b58ed18bf22bbf5241fca8de7b44c2`. Unit/Robolectric: 165/165; API24: 10/10; API25: 10/10; API35: 10/10; Maestro: 5/5; lint, debug APK assembly, release-signing fail-closed, Firestore emulator, Gitleaks, Kotlin/XML SAST, dependency lock validation and OSV all passed.
- API25 retry report artifact [18348306374](https://github.com/bowoheru37-crypto/ForPrompt/actions/runs/53006703169) was inspected: JUnit XML records 10 tests, 0 failures/errors/skips. The initial API25 emulator/ADB install failure was transient and is superseded by the successful retry.
- Debug APK artifact `18347775972`: 33,430,592 bytes; SHA-256 `4ef9a98ad83b02bef1a91062de198588cf0f6d8189afbe6c6a7832278068cfc7`. Consolidated QA evidence artifact `18348406003`: 125 files, 5 screenshots and 1 APK. Debug build only; not production signed.
- The tested source/test SHA is 10 commits behind the live integration HEAD; comparison confirms only WORKLOG and canonical LEDGER changed after that source SHA before this README/Stage 3 documentation sync. No app, test, workflow or dependency change after the validated source.
- Remaining release gates: FP-06..FP-17 review/coverage tasks and external FP-18 physical itel A70 performance/thermal acceptance, FP-19 live non-production Firebase acceptance, and FP-20 production identity/signing/governance. Hosted CI does not prove these. Issue #1 remains OPEN; do not promote to main until all mandatory gates are evidenced and explicitly authorized.


## Superseding CI checkpoint — 2027-01-01 (FP-12 regression validation)

- Active branch: `integration/forprompt-comprehensive-audit`. Main remains unchanged; no promotion. Issue #1 remains OPEN.
- Latest test source commit: `077f81a86b9586279da403e17d8696c2908dadce`. Android CI run [53011767388](https://github.com/bowoheru37-crypto/ForPrompt/actions/runs/53011767388) is still in progress at this checkpoint.
- Unit/Robolectric JUnit artifact `18347944839`: 26 suites, 167 tests, 0 failures/errors/skips. Includes passing DNS-rebinding-on-second-lookup and IPv4-mapped IPv6 loopback rejection tests. Production network policy was not changed.
- Lint, Firestore emulator, full-history Gitleaks, Kotlin/XML SAST, dependency-lock reproducibility and OSV completed SUCCESS. Debug APK assembly is in progress. API24/API25 instrumented tests remain in progress; API35/Maestro steps are pending.
- The latest branch HEAD is a documentation-only descendant of the tested source SHA; current comparison shows only WORKLOG and FP-12 audit/ledger documentation changed after the test commit. Exact final CI acceptance remains pending until all jobs conclude and reports are inspected.
- FP-02/FP-03 remain DONE-VERIFIED on prior green run `53006703169`. FP-12 is IN-PROGRESS: new unit tests pass, but API24/API25/API35 and overall run acceptance are not yet closed; NAT64/translation-range and redirect-chain gaps remain.
- Physical itel A70 telemetry, live non-production Firebase acceptance, release identity/signing/governance and the other open audit gates remain outstanding. Hosted CI does not prove these external gates.


## Latest audit and QA checkpoint — 2027-01-01

The active audit branch is `integration/forprompt-comprehensive-audit`; live Git comparison reports 568 commits ahead and 0 behind `main` (merge base `ffe58302e0efd9139029c04d5ac4bb5ade87f076`). No production promotion has occurred. See [WORKLOG](WORKLOG.md), [canonical acceptance ledger](docs/audits/LEDGER.md), and [Stage 3 audit](docs/audits/STAGE_3_CURRENT_STATE_AND_OPEN_SOURCE_REVIEW.md) for evidence and remaining gates.

Exact-source Android CI run [53011767388](https://github.com/bowoheru37-crypto/ForPrompt/actions/runs/53011767388) on test commit `077f81a86b9586279da403e17d8696c2908dadce` has passed unit/Robolectric (167/167), lint/build, release-signing fail-closed, API35, API25, Firestore emulator, Maestro (5/5), full-history Gitleaks, Kotlin/XML SAST, dependency lock reproducibility and OSV. Debug APK artifact `18348089814` is 32,195,898 bytes; Maestro evidence artifact `18350500214` contains the completed 5/5 flow run.

API24's first attempt failed before test execution during split-APK installation after ADB/emulator errors. The failure is classified as runner infrastructure, not an application assertion. The API24 retry is running; the overall workflow is not yet accepted as fully green. Physical itel A70 profiling, live non-production Firebase acceptance, release/governance and other open audit gates remain outstanding. Issue #1 remains OPEN; do not merge this branch into `main` until all mandatory gates are evidenced and the owner authorizes promotion.


## Latest audit delta — 2027-01-01

- API24 retry from Android CI [53011767388](https://github.com/bowoheru37-crypto/ForPrompt/actions/runs/53011767388) completed successfully. Its inspected JUnit artifact `18355121257` records 10 tests, 0 failures/errors/skips. This supersedes the earlier API24 retry-in-progress note.
- FP-23 deterministic Brain relevance ranking is implemented on `integration/forprompt-comprehensive-audit`: bounded query/candidate scoring, stable ties, preserved 12-item/4,800-character limits and untrusted-data framing; active prompt passed from generation call sites. Three regression tests were added.
- Exact-source Android CI [53035654075](https://github.com/bowoheru37-crypto/ForPrompt/actions/runs/53035654075) and Security [53035654120](https://github.com/bowoheru37-crypto/ForPrompt/actions/runs/53035654120) are pending/in progress for FP-23. Do not treat FP-23 as accepted until all exact-head jobs and reports pass.
- See [WORKLOG](WORKLOG.md), [acceptance ledger](docs/audits/LEDGER.md), and [online/offline Brain audit](docs/audits/ONLINE_OFFLINE_PROVIDER_MEMORY_CONNECTOR_AUDIT.md) for the detailed evidence and remaining work. Main is unchanged; Issue #1 remains OPEN.


## Latest branch reconciliation — 2027-01-01

- Live documentation HEAD before this update: ebb1a56635a5be584627fbc213e933ba7cddfed6; source/test SHA: 26d6260ace21cbe13de30c5760b080ec39e0fdfe; main: 3ed01d844315117d5fc4e6a235235f9c00b4d14d; merge base: ffe58302e0efd9139029c04d5ac4bb5ade87f076. Integration is 590 ahead / 1 behind main. No merge or promotion.
- Selective reconciliation: 36 main-changed paths, 30 overlapping, 6 main-only and 98 integration-only. Safe Brain UI, clipboard, launcher monochrome and secret-ignore improvements are on the integration branch. Sensitive Brain copy operations mark clipboard content sensitive on Android 13+.
- Exact-source Android CI run 53075005778 is still running for source SHA 26d6260ace21cbe13de30c5760b080ec39e0fdfe. Firestore, Gitleaks and Kotlin/XML SAST have passed; unit/Robolectric, API24/API25, dependency-lock and OSV checks are not yet accepted.
- The six main-only files remain unported pending adaptation: the 22-check diagnostic engine and its UI/test, API key vault-health UI, empty colors resource and duplicate ledger. Do not copy the older endpoint/Room contracts over the integration branch.
- Issue #1 remains OPEN; no open PRs. Physical itel A70, live Firebase, backup-policy owner decision and production signing/governance remain external gates.


## Latest CI correction — 2027-01-01

- Android CI 53075005778 on source 26d6260ace21cbe13de30c5760b080ec39e0fdfe passed 172/172 unit/Robolectric tests, lint, debug APK assembly, release-signing fail-closed, Firestore, Gitleaks, Kotlin/XML SAST, dependency locks and OSV. Its API25 instrumentation had 1 failure out of 10: a stale test expected "Knowledge & Memory" after the UI title changed to "Knowledge Base & Memory". Artifact 18376270838 confirms the single failure.
- Corrected only the assertion in ExampleInstrumentedTest.kt; source commit 556e9fd857f77f932718270487619a0cea4e3929. New exact-source Android CI 53075782061 and Security 53075782057 are pending/in progress. The earlier run is not final acceptance.


## Superseding exact-source QA acceptance — 2027-01-01

- Android CI run [53075782061](https://github.com/bowoheru37-crypto/ForPrompt/actions/runs/53075782061) completed SUCCESS on source/test SHA `556e9fd857f77f932718270487619a0cea4e3929`. Current integration documentation HEAD `dba338465427fe606b797e2b840aa2faef8f57e5` is one documentation-only commit ahead; no application, test, workflow or dependency paths changed after the validated source.
- Results: unit/Robolectric 27 suites / 172 tests, 0 failures/errors/skips; API24 10/10; API25 10/10; API35 10/10; Maestro 5/5; build and lint PASS. Firestore emulator, Gitleaks, Kotlin/XML SAST, dependency-lock reproducibility and OSV all PASS in the same workflow.
- Consolidated evidence artifact [18377235035](https://github.com/bowoheru37-crypto/ForPrompt/actions/runs/53075782061) contains 148 files, five screenshots, test reports, logs, SARIF and SHA-256 manifest. Debug APK is 33,430,632 bytes; SHA-256 `affae03c253a28ef205decd3d0791fb8d26a0afc2888c5153f0dbc83c2cfb0ef`. Debug only; not a production-signed release.
- FP-21/22/23 and the safe FP-24 reconciliation batch are DONE-VERIFIED. Six main-only files remain deliberately unported pending architecture/security/data-model adaptation. Main is unchanged; Issue #1 remains OPEN.
- Hosted emulator and CI evidence does not establish physical itel A70 performance/thermal acceptance, live Firebase Auth/App Check, backup-policy approval or production signing/governance. Do not promote to main without those gates and explicit owner authorization.
