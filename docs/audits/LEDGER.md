# ForPrompt Issue #1 — Canonical Gate Ledger

## Local workspace baseline execution result — 2026-12-31

- Local container inspection: current directory `/`; no repository checkout, no `./gradlew`, no Android SDK / `ANDROID_HOME`; installed JDK is OpenJDK 21.0.12, not required JDK 17.
- Executed exact requested commands; each returned exit 127 with `bash: ./gradlew: No such file or directory`:
  - `./gradlew --no-daemon :app:testDebugUnitTest` — UNVERIFIED (not executed; wrapper absent).
  - `./gradlew --no-daemon :app:lintDebug` — UNVERIFIED (not executed; wrapper absent).
  - `./gradlew --no-daemon :app:assembleDebug` — UNVERIFIED (not executed; wrapper absent).
- This is an execution-environment limitation, not an application test failure. Use remote exact-SHA GitHub Actions evidence for Android validation; do not infer local results.
- Current documentation branch HEAD at this update: `a2ec2f50c11cf115c2724edcc4c47769be000ff6`; application/test validation remains tied to source/test SHA `94f06d4b7abdb7d9b1531065a9cbc5798986a967`.


## Phase 0 source-marker inventory completion — 2026-12-31

- Recursive Git tree at source/test SHA `94f06d4b7abdb7d9b1531065a9cbc5798986a967`: 167 tracked files. The Kotlin production and test/instrumentation paths were fetched and scanned: 78 Kotlin files, 0 occurrences of TODO/FIXME/XXX/HACK markers. This is a marker scan only; it does not prove all code is reachable or free of defects.
- Production code is grouped under core, data (AI, deploy, game, GitHub, IO, local DB, network, repository, runtime, visual), diagnostics and UI/screens/theme. Test suites cover Room/sync, Firestore mappings and rules, bounded IO/archive, DNS/SSRF, runtime budgets, audio, provider protocol/credential isolation, diagnostics and backup policy.
- Duplicate/dead-code disposition: no source or asset deletion is justified by filename similarity. Existing duplicate Visual Lexicon Markdown assets and stale-path source-text candidate remain retained until complete reference/provenance proof. No broad extraction/refactor or constructor/API removal performed.
- Live docs HEAD after this inventory is `0f2282500475e35d6e3ae388d70c130067913c64`; code validation remains scoped to source/test SHA `94f06d4b7abdb7d9b1531065a9cbc5798986a967`. Local `git status` remains UNVERIFIED because no local checkout is attached to this execution environment.


## Superseding checkpoint — Hub instrumentation correction — 2026-12-31

- Current integration HEAD: `94f06d4b7abdb7d9b1531065a9cbc5798986a967`; main remains `ffe58302e0efd9139029c04d5ac4bb5ade87f076`; integration 511 ahead / 0 behind; merge base main. No main promotion.
- FP-21 diagnostics test correction remains IN-PROGRESS: JSON schema is now asserted through `JSONObject.getString("schema")`, with `app.sourceRevision` checked structurally. The intermediate CI run on the prior test commit was superseded by the next test commit; no pass is claimed.
- FP-22 Hub instrumentation correction: API24/API25 baseline failures were caused by asserting an item in a LazyColumn before scrolling it into the viewport. Added stable semantics tags to the Hub list and sync card, then explicit `performScrollToNode(hasTestTag("hub_sync_card"))` before text assertions. Test expectations remain intact; this is not a skip or relaxed assertion.
- Changed paths in this batch: `app/src/main/java/com/example/ui/screens/HubScreen.kt` (test tags only) and `app/src/androidTest/java/com/example/ExampleInstrumentedTest.kt` (scroll-to-node setup). Commits: `5603951c76fdaaf8e9b7b491a2925eb05d4d48a1`, `94f06d4b7abdb7d9b1531065a9cbc5798986a967`.
- Exact-head CI lookup for `94f06d4b7abdb7d9b1531065a9cbc5798986a967` returned no run at query time. No local Gradle result is available. Unit/lint/build/API24/API25/API35/Maestro must remain unverified until the new run and artifacts are inspected.
- Next batch: verify the combined exact-head workflow; investigate any actual remaining failures only from its logs/artifacts. Keep P0 FP-08 blocked on owner backup-policy decision; do not alter release backup behavior without the complete inventory and explicit policy.


## Superseding live reconciliation and baseline — 2026-12-31 (current pass)

- Repository refs verified through GitHub: `main=ffe58302e0efd9139029c04d5ac4bb5ade87f076`; `integration/forprompt-comprehensive-audit=55a22f6b5dc5f81c33328dce4ebd4968e0a9c319`; integration is 507 commits ahead / 0 behind; merge base is main. The older `78fb3b56...` value is the parent of current main, not its current HEAD.
- GitHub repository metadata confirms default branch `main`, public repository, and both `main` and integration refs. Integration is the only work target. PR #2 is CLOSED/MERGED (main-to-integration reconciliation); Issue #1 remains OPEN. Branch metadata reports main unprotected.
- Remote tree inventory: 167 tracked files; root Android Gradle/Kotlin project with `app/src/main/java/com/example/{core,data,diagnostics,ui}`, resources, tests, Firebase rules/emulator, two workflows (`android-ci.yml`, `security-scans.yml`) and five Maestro journeys. No filename containing TODO/FIXME was found; content-wide TODO/FIXME/dead-code/duplicate proof remains OPEN. No source file deletion is authorized by this inventory.
- Pre-edit review completed for README.md, WORKLOG.md, metadata.json, all 12 existing `docs/audits/*.md` files, both workflows, `firestore.rules`, `firestore.test.js`, .env.example, .gitignore, main/debug manifests and backup resources. Existing `docs/audits/LEDGER.md` is the canonical equivalent ledger; do not create a duplicate RECONCILIATION_LEDGER.md.
- P0 security disposition: debug variant explicitly disables backup and excludes all SharedPreferences in legacy/cloud/device-transfer rules; main/release variant keeps allowBackup=true and excludes provider vault, cloned repositories and Room DB from cloud backup. FP-08 cannot be closed safely until complete release data-path inventory and owner backup-policy decision. No backup/security control was weakened or changed.

### Baseline evidence before corrective test change

- Local workspace commands `./gradlew --no-daemon :app:testDebugUnitTest`, `./gradlew --no-daemon :app:lintDebug`, and `./gradlew --no-daemon :app:assembleDebug`: UNVERIFIED; this workspace has no confirmed checkout/Gradle wrapper/JDK17/Android SDK attachment. Do not infer a local pass.
- Exact branch-head CI run 52968954801 on `0f7190b9807c46abc42b35967a64064a3431594d`: unit/Robolectric 165 tests, 1 failure (`OnDeviceDiagnosticsTest.runAndExport_writesBoundedEvidenceArchiveWithManifest`, raw JSON schema substring assertion); lint and APK assembly were skipped because the unit task failed. Firestore emulator job passed. API24 and API25 instrumentation each completed 10 tests with 2 failures in Hub navigation because the lazy sync card was not brought into the viewport; emulator logs also contained adb startup warnings. API35/Maestro were skipped. Exact-head security subjobs: Gitleaks, lock reproducibility, MobSFScan/SAST baseline and OSV passed; OSV reported no issues. The standalone security run 52968954774 was cancelled, so it is not counted as a separate pass.
- Downloaded and inspected unit-test artifact 18332105822; JUnit XML confirms the sole Robolectric failure at OnDeviceDiagnosticsTest.kt:47. The archive exists and the expected entry is present; the failure is the raw substring assertion, not archive creation.
- Corrective test-only commit `55a22f6b5dc5f81c33328dce4ebd4968e0a9c319` parses the JSON with `JSONObject` and compares `schema` structurally; it also verifies `app.sourceRevision` as a JSON property. No production implementation changed. Exact-head CI for this commit is not yet returned; keep FP-21 IN-PROGRESS.

### Current task status policy

Only current task statuses are `DONE-VERIFIED`, `DONE-UNVERIFIED`, `IN-PROGRESS`, `OPEN`, `BLOCKED-EXTERNAL`, and `SUPERSEDED`. Historical run conclusions (PASS/FAIL/CANCELLED) are evidence outcomes, not task statuses. FP-D01..FP-D10 remain protected from reimplementation; their evidence remains scoped to their recorded SHAs. FP-08 is blocked on owner policy; FP-18/19/20 remain blocked on physical device, non-production Firebase and production governance evidence respectively.


## Superseding validation checkpoint — 2026-12-31 19:41 WIB

- Latest candidate SHA: `f791781e05e821d259aec7e630ccafad731478a7`; main unchanged at `ffe58302e0efd9139029c04d5ac4bb5ade87f076`.
- CI #298 / 52965882829 on `5e9c0f0...` failed at `CodexScreen.kt:544` due to `SMARTCAST_IMPOSSIBLE` on delegated `codexRunState`; unit tests did not execute.
- Corrected by capturing the StateFlow value into a stable local in commit `f791781...`. Storage roundtrip also now checks successful deletion.
- New exact-head Android CI 52966366780 and Security 52966366766 are queued. Prior #298 Gitleaks, SAST, Firestore emulator, dependency reproducibility and OSV PASS apply only to the failed earlier SHA; do not promote them as exact-head results.
- Keep FP-21 OPEN until the corrected exact-head CI, archive test, APK artifact and physical device acceptance are proven. In-app screenshots remain NOT_CAPTURED; CI Maestro screenshots must be checked separately.

## Superseding diagnostics checkpoint — 2026-12-31 19:38 WIB

- Runbook: [docs/runbooks/ON_DEVICE_DIAGNOSTICS.md](../runbooks/ON_DEVICE_DIAGNOSTICS.md).

- Candidate source/test SHA: `5e9c0f0376bd8ff66bd4233579ce85208d9211f7`.
- Integration branch is 501 ahead / 0 behind main; main HEAD `ffe58302e0efd9139029c04d5ac4bb5ade87f076` remains unchanged.
- Android CI #298 / run 52965882829 is in progress on the exact candidate SHA. Static secret/permission policy, Gitleaks, MobSFScan/SAST and Firestore emulator checks have passed. Unit/Robolectric, API24/API25 instrumentation, lint, APK assembly, dependency lock/OSV and API35/Maestro are not yet accepted.
- One-tap diagnostics UI/exporter commits: `25ef73488a3aca78716d97697dcd8e2183b1dba3`, `0a7167d5cfda49af7d34592b96b313436b15d62f`; archive test: `5e9c0f0376bd8ff66bd4233579ce85208d9211f7`.
- CI APK source revision is embedded from `GITHUB_SHA`; app report binds it to the run. APK archive includes HTML/JSON/log/performance/security-status/acceptance/checksum files. Screenshots are marked NOT_CAPTURED in-app; CI screenshots are separate and require exact-SHA verification.
- Physical itel A70 test, APK install, screenshots, runtime profiling and low-RAM acceptance remain external/unverified. Issue #1 stays OPEN.

Last reconciled: 2026-12-31 17:13 WIB
Live integration recheck before this ledger update: 0a5836c4d7a73c6f9ec5cc648a895c8083869d01 (445 ahead / 0 behind main).
Repository: https://github.com/bowoheru37-crypto/ForPrompt
Work branch: integration/forprompt-comprehensive-audit
Live integration HEAD: ca5ae4f8b33968c39cddb6b4385648683dfb7393
Live main HEAD: ffe58302e0efd9139029c04d5ac4bb5ade87f076
Compare: 437 ahead / 0 behind; merge base = main HEAD.
Issue #1: OPEN. No open PRs were returned by the live issue search.

Only allowed current task statuses: DONE-VERIFIED, DONE-UNVERIFIED, IN-PROGRESS, OPEN, BLOCKED-EXTERNAL, SUPERSEDED. Historical run conclusions are evidence outcomes, not task statuses. Evidence must match the exact SHA. Queued, failed, cancelled and in-progress runs are not PASS.

| Task ID | Status | Scope file | Bukti SHA dan run ID | Tanggal | Catatan |
|---|---|---|---|---|---|
| FP-D01 | DONE-VERIFIED | ForgeDatabase.kt, ForgeRepository.kt, ForgeViewModel.kt, ForgeDatabaseSyncTest.kt | Android run 52949931948, source SHA 69a9640eea9a16f5e65344df56a04f233f4808f1; unit report 18324960209 | 2026-12-31 | SKIPPED_ALREADY_VERIFIED after current-scope recheck; no implementation rewrite. Five-entity compare-and-mark regression test passes in the 164-test unit suite; static scan confirms all five families/direct completion paths use compare-and-mark. The later 6e29 test-only commit did not change this scope. |
| FP-D02 | DONE-VERIFIED | Models.kt, ForgeCoreUnitTest.kt, Firestore update mapping | Android run 52949931948, source SHA 69a9640eea9a16f5e65344df56a04f233f4808f1; unit report 18324960209 | 2026-12-31 | SKIPPED_ALREADY_VERIFIED after current-scope recheck; no implementation rewrite. Five-model update-map invariant test passes; userId/createdAt excluded and connector kind immutable. Later 6e29 commit did not change this scope. |
| FP-D03 | DONE-VERIFIED | ForgeRepository.kt, ForgeDatabaseSyncTest.kt, Firestore rules tests | Android run 52949931948 and Security run 52949932516, source SHA 69a9640eea9a16f5e65344df56a04f233f4808f1; unit report 18324960209 | 2026-12-31 | SKIPPED_ALREADY_VERIFIED after current-scope recheck; no implementation rewrite. Tombstone snapshot protection and queued clear cutoff tests pass; Firestore emulator 5/5. Later 6e29 commit did not change this scope. |
| FP-D04 | DONE-VERIFIED | ForgeViewModel.kt, NetworkConnectivityPolicy.kt, ForgeRepository.kt | Android run 52949931948, source SHA 69a9640eea9a16f5e65344df56a04f233f4808f1; unit report 18324960209 | 2026-12-31 | SKIPPED_ALREADY_VERIFIED after current-scope recheck; no implementation rewrite. NetworkConnectivityPolicyTest passes; source review confirms validated-network predicate, single pending sync Deferred and onCleared callback/audio cleanup. Later 6e29 commit did not change this scope. |
| FP-D05 | DONE-VERIFIED | RemoteEndpointPolicy.kt, RemoteEndpointPolicyTest.kt | Android run 52949931948, source SHA 69a9640eea9a16f5e65344df56a04f233f4808f1; unit report 18324960209 | 2026-12-31 | SKIPPED_ALREADY_VERIFIED after current-scope recheck; no implementation rewrite. 15 endpoint tests pass, covering mixed/empty DNS, special IPv4/IPv6, local zones, metadata aliases and localhost variants. Later 6e29 commit did not change this scope. |
| FP-D06 | DONE-VERIFIED | GitHubRepoCloner.kt, GitHubRepoClonerPolicyTest.kt | Android run 52949931948, source SHA 69a9640eea9a16f5e65344df56a04f233f4808f1; unit report 18324960209 | 2026-12-31 | SKIPPED_ALREADY_VERIFIED after current-scope recheck; no implementation rewrite. 10 cloner policy tests pass, including path traversal, compression ratio, budgets, restore and TLS downgrade/private DNS. Later 6e29 commit did not change this scope. |
| FP-D07 | DONE-VERIFIED | BoundedInputReader.kt, JsWasmSandboxRunner.kt, GitHubRepoCloner.kt and related tests | Android run 52949931948, source SHA 69a9640eea9a16f5e65344df56a04f233f4808f1; unit report 18324960209 | 2026-12-31 | SKIPPED_ALREADY_VERIFIED after current-scope recheck; no implementation rewrite. Bounded reader tests 7/7, sandbox input/binary/bridge limits and cancellation checks pass; bounded stream/cancellation behavior retained. Later 6e29 commit did not change this scope. |
| FP-D08 | DONE-VERIFIED | package-lock.json, app/gradle.lockfile, Gitleaks/MobSF/OSV workflows | Security run 52949932516, exact SHA 69a9640eea9a16f5e65344df56a04f233f4808f1; SARIF artifact 18324060547 | 2026-12-31 | SKIPPED_ALREADY_VERIFIED after current exact-source Security success: full-history Gitleaks, MobSFScan, npm/Gradle lock reproducibility and OSV all succeeded; OSV says No issues found. Later 6e29 commit did not change these scopes. |
| FP-D09 | DONE-VERIFIED | AppCheckInit.kt, GeminiService.kt, IntegrationsClient.kt, Firebase/Wandbox tests | Android run 52949931948 and Security run 52949932516, source SHA 69a9640eea9a16f5e65344df56a04f233f4808f1; API24/25/35 artifacts and unit report | 2026-12-31 | SKIPPED_ALREADY_VERIFIED after current-scope recheck; no implementation rewrite. Unit and API24/25/35 instrumentation each pass their recorded suites; local-only Firebase/no-config and DNS/offline guards retained. Later 6e29 commit did not change these scopes. |
| FP-D10 | DONE-VERIFIED | .github/workflows/android-ci.yml and .github/scripts/tests/test-ensure-debug-app-installed.sh | Android run 52949931948, source SHA 69a9640eea9a16f5e65344df56a04f233f4808f1 | 2026-12-31 | SKIPPED_ALREADY_VERIFIED after current-scope recheck. POSIX install-guard tests passed; workflow has Markdown-only push paths-ignore and full pull_request trigger. Later 6e29 commit changes only Maestro YAML, not workflow scope. |
| FP-01 | IN-PROGRESS | Git refs, workflow runs, Issue #1 | Pre-ledger-sync integration HEAD faeba39a3a301e115e0a3828f5f302e16241e3c7; source/test SHA 1e44b60016b58ed18bf22bbf5241fca8de7b44c2; Android run 53006703169 | 2027-01-01 | Verified immediately before this ledger sync: main `ffe58302e0efd9139029c04d5ac4bb5ade87f076`; integration `faeba39a3a301e115e0a3828f5f302e16241e3c7`; branch compare 539 ahead / 0 behind, merge-base main. Open PRs: 0; only open issue is #1, still OPEN. Run 53006703169 targets `1e44b60016b58ed18bf22bbf5241fca8de7b44c2`, remains IN_PROGRESS. Firestore, API24, full-history secret scan, Kotlin/XML SAST, dependency-lock validation, OSV, unit/Robolectric, lint, debug APK assembly, POSIX install guard and signing fail-closed steps completed SUCCESS. API25 job `164126081197` completed FAILURE before JUnit execution: emulator console startup failure, ADB daemon/remote-shell unresponsiveness, `ShellCommandUnresponsiveException` during split-APK upload, UTP `Failed to install split APK(s)`, and missing connected-test XML; no assertion/JUnit test failure recorded. Treat as unresolved emulator/ADB transport/install failure pending rerun, not an app regression or API25 pass. Primary Android/API35+Maestro job `164126081246` remains IN_PROGRESS. Compared source/test SHA to this ref: only `WORKLOG.md` and `docs/audits/LEDGER.md` differ; no app/test/workflow/dependency changes after the tested SHA. |
| FP-02 | OPEN | .github/workflows/android-ci.yml, Android tests and artifacts | Android 52955197233 on SHA 6ced4c56ec05465f2b39307038a44efdcef538a8 | 2026-12-31 | Completed: 164 unit/Robolectric tests (0 failures/errors/skips), lint PASS, debug APK assembly PASS, release signing fail-closed guard PASS, Firestore emulator 5/5, API24 10/10, API25 10/10. API35 instrumented + Maestro still running. Artifacts: unit 18325662488, API24 18326072994, API25 18326745428, debug APK 18326531742 (32,177,123 bytes). Owner: audit engineer. Next: inspect API35 and Maestro artifact/log. |
| FP-03 | IN-PROGRESS | .maestro/02_codex_js_sandbox.yaml, app/src/main/java/com/example/data/runtime/JsWasmSandboxRunner.kt, CodexScreen.kt | Failed-run 53003462803 / job 164115360910; artifact 18346687444; screenshot and hierarchy step-022; correction commit 1e44b60016b58ed18bf22bbf5241fca8de7b44c2; Android run 53006703169 queued | 2027-01-01 | Artifact screenshot and Compose accessibility hierarchy prove the app output contains `sandbox-source-ready`, `42`, and `[eval] undefined` in a single Text node tagged codex_sandbox_output_text. Maestro's standalone `assertVisible: "42"` fails because the substring is not a separate node. This is a test matcher mismatch, not evidence of runtime failure. Updated the fixture to set `window.__forgeSourceExecuted`, probe that state to produce 42, and assert the complete standalone `[eval] 42` output. Exact-head CI run 53006703169 is queued; do not mark verified until the Maestro flow passes. |
| FP-04 | OPEN | README.md, WORKLOG.md, docs/audits/, Issue #1 | Current source SHA 6ced4c56ec05465f2b39307038a44efdcef538a8; live docs HEAD 0bda6f636fe28e964fc141c422f5beebfcb953a8 | 2026-12-31 | Superseding task reports, runbooks, D-task evidence, FP-06 link audit and FP-09 inventory are recorded. README/Stage3/Issue still require final sync to current Android run conclusion. Owner: audit engineer. Next: batch-sync all status sources after API35/Maestro completes. |
| FP-05 | DONE-VERIFIED | Issue #1 body/checklist | Issue #1 updated 2026-12-31; https://github.com/bowoheru37-crypto/ForPrompt/issues/1 | 2026-12-31 | FP-01..FP-20 checklist exists in the master issue; no duplicate sub-issues created. SKIPPED_ALREADY_VERIFIED: no change to this checklist task. |
| FP-06 | OPEN | All 21 Markdown files; README, WORKLOG and Stage 3 | Audit commit c9b20c732059acc7eb7ac4660d89f040b90843e5; tree snapshot 6e29d902e0346fae220d2289946896f2c1312b8f | 2026-12-31 | Scanned all 21 tracked Markdown files for relative Markdown links; found and fixed two malformed CI #133 link destinations in WORKLOG and Stage 3. No other broken relative Markdown targets found. External URL reachability and broader non-Markdown terminology scan remain open. Owner: audit engineer. Next: validate external links and scan source/config docs. |
| FP-07 | OPEN | Repository-wide source, manifest, resource, reflection and asset references | No complete current-head dead-code evidence | 2026-12-31 | No file deletion performed or authorized. Similar filenames are not evidence. Owner: audit engineer. Next: prove references before reporting candidates. |
| FP-08 | BLOCKED-EXTERNAL | Room migrations, WebView, backup rules, MobSF SARIF | Security 52949932516, SHA 69a9640eea9a16f5e65344df56a04f233f4808f1; SARIF artifact 18324060547; triage doc c8e4c94027d585000b6fed4162c9b0739feb0ebb | 2026-12-31 | 39 MobSF findings across 12 rule IDs triaged in docs/audits/FP-08-MOBSF-MANUAL-TRIAGE.md. Room SQL, logging, WebView and cleartext findings have evidence-based dispositions; allowBackup=true remains a TRUE POSITIVE/residual control gap pending complete data-path inventory and owner policy decision. Owner: audit engineer + repository owner for backup decision. Next: repository owner completes the exact policy decision and release data-path/restore steps in FP-08-MOBSF-MANUAL-TRIAGE.md. |
| FP-09 | OPEN | package-lock.json (646 npm packages), app/gradle.lockfile (547 Gradle coordinates), docs/audits/FP-09-DEPENDENCY-LICENSE-PROVENANCE.md | Inventory commit 944a13ba2cc5356a6bc0a91d51c83931d8abec35; Security 52955197677 SUCCESS on SHA 6ced4c56ec05465f2b39307038a44efdcef538a8 | 2026-12-31 | npm license fields: 645/646 present; fuzzy@0.1.3 missing license metadata. Gradle lock has 547 coordinates but no embedded license/source metadata. Lock reproducibility and OSV passed again on current source SHA. Full Gradle POM/license/provenance review remains open. Owner: audit engineer. Next: obtain authoritative Gradle metadata and fuzzy license evidence. |
| FP-10 | OPEN | GitHub archive clone, WorkspaceBundleIo, bounded stream tests | Coverage map commit 7488539d8d3ffc207ceb041464d4bbd4e01de9c9; source SHA 69a9640eea9a16f5e65344df56a04f233f4808f1 | 2026-12-31 | Existing coverage mapped: bounded stream exact/oversize/zero-read/cancellation; JSON import/export caps; ZIP traversal, ratio, entry/path budget and clone restore. Missing: actual ZIP bomb fixtures, disk-full injection, interrupted extraction cleanup, rollback failure and concurrent operations. No tests duplicated or source changed. Owner: audit engineer. Next: add narrow tests only where an existing seam supports them. |
| FP-11 | OPEN | SecureKeyStore, Android Keystore instrumentation and backup rules | Coverage map commit b8bac06fc63383fad89890c4e91cb7f308f99dff; source SHA 69a9640eea9a16f5e65344df56a04f233f4808f1 | 2026-12-31 | Existing owner isolation, size cap, legacy marker, rotation and backup-exclusion tests mapped. Missing: key-loss, rotation rollback/deletion failure, restore/reinstall and Keystore deletion failure. No stable injectable Keystore seam found in inspected constructor; no broad constructor refactor made. Owner: audit engineer. Next: design focused failure seam only with a failing reproducer. |
| FP-12 | OPEN | RemoteEndpointPolicy.kt, GitHubRepoCloner.kt and related tests | Coverage map commit 9558303b674962d8ce3c9541432d4d9bbbd862b4; source SHA 69a9640eea9a16f5e65344df56a04f233f4808f1 | 2026-12-31 | Existing 15 endpoint tests and 10 cloner policy tests are mapped in docs/audits/FP-12-DNS-SSRF-COVERAGE.md. Missing targeted cases: rebinding, IPv4-mapped IPv6 and NAT64/translation; real redirect-chain integration remains unverified. FP-D05/FP-D06 not reimplemented. Owner: audit engineer. Next: add narrow regression tests after current Android workflow completes. |
| FP-13 | OPEN | .maestro/01..05 journeys, Android API24/25/35 | Test commit 6ced4c56ec05465f2b39307038a44efdcef538a8; Android 52955197233 IN_PROGRESS; Security 52955197677 SUCCESS | 2026-12-31 | Previous run 52952841863: API24/25/35 10/10 each, Maestro 4/5 passed; only Codex JS Sandbox nested horizontal selector failed. Explicit swipe fix committed in 6ced4c5. Current exact-source run has API24/25 10/10, unit 164, Firestore 5/5, lint/build/signing guard PASS; API35/Maestro pending. Offline airplane-mode and process-death journey still needs explicit coverage. Owner: audit engineer. Next: inspect current Maestro result, then add explicit offline mode/process-death test. |
| FP-14 | OPEN | ForgeViewModel.kt, ForgeRepository.kt, existing tests | No extraction commit authorized by evidence in this checkpoint | 2026-12-31 | No broad refactor performed. Require focused seam and behavior-preserving regression test before each extraction. Owner: audit engineer. Next: defer until a concrete seam and tests are identified. |
| FP-15 | OPEN | Compose, media, runtime, network, audio and WebView code | Static audit commit c6dd389fddfa5eff98dc7f2217bb5f6c72222213; source SHA 69a9640eea9a16f5e65344df56a04f233f4808f1 | 2026-12-31 | Static observations documented: lifecycle-aware StateFlow collection, stable LazyColumn keys, sampled bitmap decode, bounded file input, network timeouts/redirect policy, AudioTrack release and WebView cleanup. Profiling/recomposition/jank/thermal/native heap evidence is absent. Owner: audit engineer + device operator. Next: collect FP-18 physical profile. |
| FP-16 | OPEN | app/build.gradle.kts, proguard-rules.pro, release artifact reports | Audit commit af2d01de599cf98993070bdd621dfed6b53da4f8; source SHA 69a9640eea9a16f5e65344df56a04f233f4808f1; debug artifact 18323373237 | 2026-12-31 | Release minify is disabled and resource shrinking is not enabled; no baseline profile found. Debug APK is 32,177,130 bytes and is not a release size baseline. Signing guard is not a production signature. Owner: audit engineer + release owner. Next: evaluate narrow keep rules and a dedicated release-validation build before enabling shrink. |
| FP-17 | OPEN | Lifecycle/resource ownership, cache/queue bounds, bitmap/audio/WebView | Audit commit 853f66ac54af1e59a773ace7145aca4bdf2b0688; source SHA 69a9640eea9a16f5e65344df56a04f233f4808f1 | 2026-12-31 | Static checklist documents ViewModel callback/sync/audio cleanup, bitmap bounds/recycling, stream scopes and WebView destruction. Sustained PSS/GC/ANR/OOM/leak testing and full repository queue/cache inventory remain unverified. Owner: audit engineer + device operator. Next: execute physical stress profile. |
| FP-18 | BLOCKED-EXTERNAL | Physical itel A70 device, docs/evidence/ITEL_A70_OFFLINE_FIELD_TEST.md and docs/runbooks/FP-18-ITEL-A70-FIELD-ACCEPTANCE.md | User-supplied screenshot evidence catalogued in docs/evidence/ITEL_A70_OFFLINE_FIELD_TEST.md (10 PNGs, 686x1536 with SHA-256); runbook commit 48ad007458d6195b5a78a3fc6f1094f67182fae4 | 2026-12-31 | Ten user-supplied screenshots document Local Test Mode, Providers, Create, Runtime Lab, Hub, Chat and Codex; they are functional observations only. No independent device build fingerprint/RAM/chipset or PSS/GC/jank/ANR/OOM/thermal/battery telemetry exists. Runbook defines remaining measurements. Owner: repository owner/device operator. Required: attach real device metrics and exact APK/source hashes. |
| FP-19 | BLOCKED-EXTERNAL | Non-production Firebase and docs/runbooks/FP-19-FIREBASE-NONPRODUCTION-ACCEPTANCE.md | Runbook commit d30f38452fd8fe5fd01b3d7e79713f12278840d7; Firestore emulator run 52949932516 is not live Firebase evidence | 2026-12-31 | Runbook covers Auth, App Check, rules, two-account isolation, five entity families, offline replay and conflict recovery. Owner: repository owner/Firebase administrator. Required: real non-production project evidence; emulator PASS alone does not qualify. |
| FP-20 | BLOCKED-EXTERNAL | Production identity/signing/GitHub governance/distribution and docs/runbooks/FP-20-PRODUCTION-RELEASE-GOVERNANCE.md | Runbook commit 98ad228740c8eec95da2ba3cbf14c03f17558cb6; no production signature/settings evidence | 2026-12-31 | Runbook defines app identity, externally signed APK/AAB, branch protection, required checks and distribution evidence. Owner: repository owner/release owner. No settings changed and no production signing claimed. |

| FP-22 | IN-PROGRESS | app/src/main/java/com/example/ui/screens/HubScreen.kt, app/src/androidTest/java/com/example/ExampleInstrumentedTest.kt | Baseline Android CI 53002080752 on 94f06d4b7abdb7d9b1531065a9cbc5798986a967; corrective source/test commit f2bc37b55f15e5b7d7252564a14c8ef3799b1068 | 2026-12-31 | API24 job 164110700693 and API25 job 164110699906 both failed the same single Hub test: after returning from one destination the test remained scrolled to Sync and attempted to tap the offscreen Brain card. Corrected by scrolling hub_content_list to each cardTag before every destination tap; all original destination and return assertions remain. Exact-head CI for f2bc37b is pending; no pass claimed. |
| FP-23 | OPEN | BrainContextBuilder.kt, GeminiService.kt, ForgeViewModel.kt, GeminiServicePromptSafetyTest.kt | Source review at 94f06d4b7abdb7d9b1531065a9cbc5798986a967; existing tests cover framing/bounds/dedup but not prompt relevance ordering | 2026-12-31 | P0 gap from ONLINE_OFFLINE_PROVIDER_MEMORY_CONNECTOR_AUDIT.md: buildAiContextBlock injects the first bounded enabled Brain entries without using the current user query; no deterministic relevance ranking or ordering test exists. Preserve current owner-scoped data flow and untrusted-data framing. Next: add bounded deterministic lexical relevance ordering with stable ties, pass query from existing prompt call sites, and add regression tests; no new dependency or model call. |
| FP-21 | IN-PROGRESS | app/src/test/java/com/example/diagnostics/OnDeviceDiagnosticsTest.kt, app/src/main/java/com/example/diagnostics/OnDeviceDiagnostics.kt | Baseline run 52968954801 on 0f7190b9807c46abc42b35967a64064a3431594d; fix 55a22f6b5dc5f81c33328dce4ebd4968e0a9c319; current test head 94f06d4b7abdb7d9b1531065a9cbc5798986a967 | 2026-12-31 | Reopened after JUnit artifact 18332105822 proved the archive and ZIP entry existed but the raw JSON schema substring assertion failed at line 47. Replaced it with structural JSONObject schema and app.sourceRevision assertions. First corrective commit's CI was superseded by the next test batch; the combined current-head workflow result is pending/unavailable at this checkpoint. Production diagnostics implementation is unchanged. |

## Already-verified work protection

FP-D01 through FP-D10 are excluded from reimplementation. Existing source,
tests and history remain the evidence baseline. Reopen only after a failing
regression test or exact-head CI proves a regression.

## Workspace capability limitation

The connected GitHub repository reports push permission, but the current
execution workspace is not a local Git clone: no .git directory, branch
checkout, remote, local working tree or local Android SDK/emulator exists.
GitHub remote reads and workflow operations are available. No local
commit/build/device claim is made. Remote documentation-only commits can
be made through the authenticated GitHub connection; source remediation
requiring a local build/test cycle is blocked until a repository workspace
is available.

## Promotion rule

Keep Issue #1 OPEN. Do not merge/promote to main, create a release, change
GitHub settings, delete files/branches, or accept risk without the
repository owner's explicit authorization and required evidence.


## Superseding live checkpoint — 2026-12-31 (run 52949931948)

- Source/workflow SHA: 69a9640eea9a16f5e65344df56a04f233f4808f1.
- Main: ffe58302e0efd9139029c04d5ac4bb5ade87f076.
- Integration at documentation refresh: 853f66ac54af1e59a773ace7145aca4bdf2b0688; 468 ahead / 0 behind; main is merge base.
- Security run 52949932516: SUCCESS on the source SHA. Gitleaks, MobSFScan, dependency lock validation and OSV completed successfully; OSV log says No issues found. MobSF SARIF artifact 18324060547 contains 39 findings across 12 rule IDs; manual triage is recorded in docs/audits/FP-08-MOBSF-MANUAL-TRIAGE.md.
- Android run 52949931948: IN PROGRESS on the same source SHA at this checkpoint. Verified completed: unit/Robolectric 164 tests, 0 failures/errors/skips; POSIX APK guard test; lint; debug APK assembly; release signing fail-closed guard; Firestore emulator 5/5; API24 10/10; API25 10/10. API35 instrumented and Maestro remain in progress and are not counted as PASS.
- Artifacts: unit report 18324960209; API24 report 18323123529; API25 report 18324790036; debug APK 18323373237 (32,177,130 bytes).
- Added task-specific audit/runbook docs: FP-08, FP-10, FP-11, FP-15, FP-16, FP-17 reports and FP-18, FP-19, FP-20 runbooks. FP-D01..FP-D10 remain protected from reimplementation.
- No source application change was made in the docs-only commits after the source SHA. Main unchanged; no merge, force-push, history rewrite, deletion or GitHub settings change.
- Issue #1 remains OPEN. Next priority: obtain final API35/Maestro result, then synchronize Issue #1 and all current documentation. Physical device, live Firebase and production release gates remain BLOCKED-EXTERNAL.


## 2026-12-31 — consolidated one-click QA checkpoint

| Scope | Status | Evidence / acceptance condition |
|---|---|---|
| Android output visibility | FIX_COMMITTED_PENDING_CI | Commit f91a598d adds a bounded Codex result panel and stable output tags after Maestro reproduced missing stdout rendering. |
| One-click QA orchestration | COMMITTED_PENDING_CI | Android CI invokes the canonical security workflow and keeps Android/API24/API25/Firestore/security jobs under one manual dispatch. |
| Evidence report and archive | COMMITTED_PENDING_CI | Always-run evidence job writes JSON manifest, Markdown summary, HTML screenshot index and SHA-256 inventory, then uploads the collected artifacts. Verify job completion and inspect artifact contents. |
| Screenshot coverage | COMMITTED_PENDING_CI | Five Maestro flows include named screenshot checkpoints. Verify all expected image files exist in the bundle; missing screenshots are not accepted. |
| Exact source validation | PENDING | Android CI run 52959488126 targets f91a598dba832e80de051f4e8c176e9891a88431. Nested reusable security jobs and evidence-bundle job must pass. |
| Device/live acceptance | OPEN | Physical itel A70 profiling and configured non-production Firebase Auth/App Check E2E remain outside hosted emulator proof. |
| Final security/release audit | OPEN | Remaining adversarial archive/vault/DNS cases, complete license/provenance, dead-code review, production signing and branch protection remain open. |


## 2026-12-31 — Maestro source-fixture correction

| Scope | Status | Evidence / next action |
|---|---|---|
| Root-cause confirmation | DONE_ANALYSIS | Screenshot and command trace in prior Maestro artifact 18325908423 show default HTML had no inline JS; probe alone could not execute. Application correctly returned an empty-source error. |
| Test-fixture correction | COMMITTED_PENDING_CI | Commit 279a60086666a4d761cbf98080abe69f4c8c10ac inserts a valid inline script into the Codex editor, runs the probe, scrolls to output, asserts 42 and captures screenshot. |
| Current acceptance run | PENDING | Android run 52959791817 targets 279a60086666a4d761cbf98080abe69f4c8c10ac. Previous run 52959488126 was superseded before completion and is not accepted. Inspect nested security jobs and evidence-bundle artifact. |


## 2026-12-31 — Maestro flow ordering correction

| Scope | Status | Evidence / next action |
|---|---|---|
| Sandbox visibility ordering | COMMITTED_PENDING_CI | Commit 9c7a9a67fd30c631639a1196ab4aa986b2b75ab0 opens the sandbox before editing the HTML fixture and returning to the probe field. |
| Exact-head test | PENDING | Android run 52959999528 and security run 52959999474 target the corrected commit. Previous run 52959791817 used the earlier fixture ordering and is not accepted. |
