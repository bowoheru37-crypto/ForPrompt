# Online/offline files, providers, models, memory and skills audit

- Audit date: 2026-12-31
- Repository: `bowoheru37-crypto/ForPrompt`
- Scope branch: `integration/forprompt-comprehensive-audit`
- Audited tree: `665dad5cf329452febe34a66e3ce73b852469ff4`
- Production baseline: `main` at `ffe58302e0efd9139029c04d5ac4bb5ade87f076`
- Status: static architecture and source inspection completed for the listed contracts; runtime/device acceptance remains open.
- Governance: no changes to `main`, no history rewrite, force-push, branch deletion or source-file deletion.

## 1. Branch and CI evidence

- `main` -> integration comparison: **278 ahead / 0 behind**, merge base is the current main HEAD.
- Branch inventory: `main` and `integration/forprompt-comprehensive-audit`; both currently report `protected=false`.
- Open issue inventory: issue #1 only. Open PR inventory: none.
- Current integration HEAD is a documentation-only commit after the latest code-validation SHA.
- The five commits after validated source SHA `93afd2ae920c2e01bf12dc5fdd0b5afe9e985c18` change only `WORKLOG.md`, Stage 3 audit Markdown, and the itel A70 evidence Markdown. Compare reports no source, test, dependency or workflow file changes in that interval.
- Android CI [run 52840656229](https://github.com/bowoheru37-crypto/ForPrompt/actions/runs/52840656229) completed **SUCCESS** on `93afd2ae920c2e01bf12dc5fdd0b5afe9e985c18`: Android build/lint/unit tests, debug APK, release signing fail-closed guard, API 35 instrumented tests, and Firestore emulator tests all passed.
- Security CI [run 52840656535](https://github.com/bowoheru37-crypto/ForPrompt/actions/runs/52840656535) completed **SUCCESS** on the same SHA: full-history Gitleaks, MobSFScan baseline, committed npm/Gradle lock reproducibility, Firestore rules tests and OSV scan passed.
- These exact-source results validate the code at `93afd2a`; documentation-only descendants do not change the tested application source. They do not constitute a fresh workflow run on the documentation-only HEAD.

## 2. Canonical data and ownership map

| Concern | Current canonical source | Online/offline boundary | Audit result |
|---|---|---|---|
| Domain enums and model IDs | `data/Models.kt` | Shared contract | ProjectKind, BrainCategory, ConnectorKind, DeployTarget and AiMode are centralized. Model IDs also appear as service constants; keep these in sync or consolidate only with regression coverage. |
| Project/chat/brain/connector/deploy records | `data/Models.kt` | Firestore DTO + Room cache entities | Create/update serializers bound field sizes and omit immutable owner/timestamp fields from updates. |
| Offline persistence | `data/local/ForgeDatabase.kt` and Room entities | Device-local | Five user-scoped cache families plus durable pending-deletion records. DAO compare-and-mark protects a newer local edit from being marked synced by an older upload snapshot. |
| Cloud sync and authorization | `data/repository/ForgeRepository.kt` | Firebase Auth + Firestore ↔ Room | Repository owns cloud authorization and sync orchestration. Five entity families have explicit mutable-field replay maps. Account switching, live configured Firebase and full conflict/replay E2E remain acceptance gates. |
| AI provider/model construction | `data/ai/GeminiService.kt` | Firebase AI Logic, online | Firebase default-app guard now prevents a raw uninitialized-app crash in local-only use. Model instances are lazy and service-owned; there is no evidenced general multi-provider routing abstraction in this Android implementation. |
| Provider and plugin metadata | `ConnectorItem` in `data/Models.kt`; Providers and PluginsGitHub screens | Local Room + Firestore metadata | Connector kind distinguishes provider, plugin and GitHub repository. `hasKey` is metadata only; raw API keys are not part of the Firestore connector model. |
| Provider credentials | `core/SecureKeyStore.kt` | Device-local | Encrypted Android Keystore-backed vault. Restore, key rotation, key loss and deletion-failure behavior require dedicated device tests. |
| Knowledge, memory and skills | `BrainItem`, `BrainCategory` in `data/Models.kt`; BrainScreen/SkillsScreen | Local cache + Firestore | One shared item contract uses category values KNOWLEDGE, MEMORY and SKILL, avoiding three parallel persistence models. |
| AI brain context | `GeminiService.kt` | Selected local brain items passed into online AI request | Context has explicit caps of 4,800 characters and 12 items. Retrieval relevance, ordering, user isolation and prompt-injection resistance need targeted tests. |
| Runtime capability | `data/runtime/RuntimeModels.kt` and interpreter classes | Mixed | Node.js, Python-Lite, Lua, WASM, Blood and Mungil declare on-device support; Go, Rust and C are cloud sandbox only. Do not label a cloud compiler as offline/local. |
| Import/export files | `data/io/BoundedInputReader.kt`, `WorkspaceBundleIo.kt`, `GitHubRepoCloner.kt` | Local files + optional network | Shared bounded stream handling exists. Atomic import rollback, disk-full and interrupted extraction remain explicit test gates. |
| Endpoint/network safety | `data/network/RemoteEndpointPolicy.kt`, `IntegrationsClient.kt` | Online HTTP(S) | Central endpoint/DNS policy and regression tests exist. Keep every user-controlled endpoint and redirect on the same guarded policy; full adversarial DNS/redirect/metadata matrix remains open. |
| Reference assets | `data/visual/VisualLexicon.kt`, `assets/visual_lexicon_v2.json`, `public/assets/aistudio/*` | Bundled/offline | Two Visual Lexicon Markdown files are identical Git blobs under different names. A separate TS-source-text file may be related. Retain until references/provenance are proven; do not delete by filename similarity. |

## 3. Online/offline capability matrix

| Capability | Offline | Online | Verified boundary |
|---|---|---|---|
| Hub/local workspace navigation | Yes | Yes | itel A70 screenshots show Local Test Mode navigation. |
| Local project and brain cache | Yes | Yes | Room-first repository design; cloud sync requires authorized Firebase UID. |
| Node.js local runtime | Yes | Yes | Screenshot reports exit 0; this is one captured workload, not broad runtime certification. |
| Python | Python-Lite subset | Full CPython via cloud sandbox | Not equivalent runtimes; unsupported syntax/features must fail clearly. |
| Lua, WASM, Blood, Mungil | Declared local | Varies | Runtime metadata says on-device; maintain conformance tests per interpreter. |
| Go, Rust, C | No local compiler claimed | Wandbox/custom cloud sandbox | Offline DNS failure is classified as OFFLINE; provide local alternatives without implying native compilation. |
| Firebase AI Logic | No | Yes, with Firebase configuration and internet | Missing default Firebase app now yields actionable configuration state. |
| GitHub repo import / remote integrations | Existing imported files can be used locally | New remote fetch requires network | DNS, redirect, archive size, path and atomic promotion policies apply. |
| Firestore sync | Local changes queue/cache | Yes, with authorized Firebase session | Outbox/replay and tombstone logic exist; live configured E2E still required. |
| Provider secrets | Local encrypted vault | Used by online provider calls | Never serialize secret values into ConnectorItem or Firestore. |
| Skills/knowledge/memory | Local cached entries | Sync and bounded AI context | Shared schema; verify context filtering and account separation. |

## 4. Findings and prioritized actions

### P0 — verify provider/model contract consistency
- `AiMode` in `Models.kt` and model constants in `GeminiService` independently encode model identifiers and labels.
- The current implementation is Firebase AI Logic-centric. A general provider adapter/router, provider-specific capability negotiation, per-user quota isolation, model availability discovery and deterministic fallback across providers are not established by the inspected code.
- Before adding adapters, define one canonical typed contract for provider identity, model capability, auth requirement, online/offline availability, limits, timeout, retryability and cancellation. Preserve the current Firebase path as an adapter and add contract tests before migrating callers.
- Do not add fake “offline AI” labels for cloud-only models.

### P0 — prove brain retrieval and prompt safety
- Knowledge, memory and skill records share one owner-scoped schema and are capped before AI context assembly.
- Add tests for cross-user exclusion, disabled-item exclusion, deterministic ranking/order, total-character/item limits, Unicode boundary handling, duplicate entries, malicious prompt instructions inside retrieved content, and no-context offline behavior.
- Treat retrieved knowledge, references, skills and connector descriptions as untrusted data; never allow them to override system policy or tool authorization.

### P1 — close offline-to-online state transitions
- Test airplane mode, DNS failure, captive portal, metered network, reconnect, request timeout, cancellation, process death and account switch.
- Confirm pending local edits and deletion tombstones survive restart and replay exactly once or idempotently.
- Confirm old account listeners and jobs are cancelled before a new account's data is observed.
- Verify that cloud-only actions are visibly disabled or return typed actionable OFFLINE/NOT_CONFIGURED errors rather than raw exceptions.

### P1 — credential and connector isolation
- Verify secret values never enter Room connector metadata, Firestore maps, logs, crash reports, export bundles, backups or screenshots.
- Test Android Keystore invalidation, backup/restore mismatch, rotation, partial deletion and app reinstall.
- Apply guarded endpoint policy to provider test, webhook, GitHub download and every redirect/DNS resolution. Keep HTTPS downgrade blocked.

### P1 — file and reference integrity
- Test archive path traversal, symlinks, duplicate normalized paths, zip bombs, file-count/byte limits, disk-full, interrupted extraction and rollback preserving the previous workspace.
- Establish the canonical Visual Lexicon source, provenance and all call-site references before consolidating duplicate Markdown/text assets.
- Ensure imported reference/skill files have bounded size, explicit encoding behavior and safe rendering; do not execute imported content implicitly.

### P2 — constructor, lifecycle and resource discipline
- Keep model construction lazy and avoid constructing duplicate model clients per screen or recomposition.
- Ensure request cancellation propagates through timeout/retry/fallback and releases response bodies/bitmaps/streams.
- Profile long-running AI streams, audio, interpreters and repeated navigation for retained contexts, buffers, listeners and coroutine jobs.
- No claim of zero NPE/ANR/FC/GC/leak/OOM/crash can be made from static review or hosted emulator CI alone.

## 5. Verification evidence and remaining gates

### Passed on exact source SHA `93afd2ae`
- Android build, lint, unit/Robolectric suite, debug APK assembly and upload.
- Release signing guard rejects release tasks without external signing secrets.
- API 35 instrumented tests.
- Firestore rules emulator suite.
- Gitleaks full-history scan, MobSFScan baseline, dependency lock reproducibility and OSV scan.

### Still not proven
- Physical itel A70 RAM/GC/jank/thermal/battery/ANR/OOM/leak/process-death/low-storage measurements.
- API 24/25 compatibility and complete Maestro journeys.
- Configured non-production Firebase Auth/App Check/Firestore, real provider generation, account switching and live offline replay.
- Full adversarial DNS/SSRF/redirect/metadata and archive failure matrix.
- Vault restore/rotation/key-loss/deletion-failure matrix.
- Manual review of residual SAST findings, license/provenance, production identity/signing and branch protection/required checks.
- Full dead-code/duplicate responsibility review, including Visual Lexicon reference provenance.

## 6. Completion policy

- Keep all work on `integration/forprompt-comprehensive-audit`.
- Keep issue #1 as the master acceptance tracker; update it with evidence rather than creating duplicate tracking issues for the same work.
- Do not merge to `main` until exact-source CI is green, all required device/live-service/security/release evidence is recorded, and the repository owner explicitly authorizes promotion.
- Do not delete, rename or consolidate similar files without call-site/provenance proof and regression coverage.
- Report completed, pending and blocked work separately; distinguish static review, emulator CI, screenshots and physical-device measurements.


## P0 Brain-context and model-catalog hardening — 2026-12-31

- Implementation branch: `integration/forprompt-comprehensive-audit`.
- Production main remains `ffe58302e0efd9139029c04d5ac4bb5ade87f076`; no main mutation, force-push, history rewrite, branch deletion, or file deletion.
- Current source checkpoint before this documentation update: `a1a80da38c961c61d0ab57ae192ab9aa0af57f46`; compare to main was **291 ahead / 0 behind** with main as merge base.
- Issue inventory: #1 only; no open PRs. Both branches report `protected=false`; required checks are not enforced by branch protection.

### Implemented
1. Added `BrainContextBuilder.kt`: Brain entries now become a bounded JSON array with category normalization, stable-ID deduplication, disabled/blank/malformed-row exclusion, Unicode-safe truncation, control/format-character normalization, JSON string escaping, and a 4,800-character / 12-entry cap.
2. The context preamble explicitly labels the content as user-authored untrusted reference data and instructs the model not to follow embedded commands, policy overrides, role changes, tool directions, or secret-exfiltration requests. This is a mitigation, not a guarantee against model prompt injection.
3. `GeminiService.buildBrainInjection` delegates to the dedicated builder; existing call sites remain compatible.
4. Added `AiModelCatalog` as the canonical source for first-party Gemini text/image identifiers. `AiMode` badges, `GeminiService` model constants, and persisted `ForgeProject` / `ChatMessage` defaults now reference the catalog.
5. The built-in provider display reads the same model catalog.
6. Providers UI now explicitly states that custom profiles are currently saved and endpoint-tested only; selection does not route generation to them. This corrects a misleading capability implication without claiming a multi-provider router exists.
7. Expanded `GeminiServicePromptSafetyTest` to cover disabled/blank entries, untrusted JSON framing, quote/newline handling, malformed categories, duplicate IDs, context budgets, empty context, and model-catalog consistency.

### Exact-source validation
- Android CI run [52845130017](https://github.com/bowoheru37-crypto/ForPrompt/actions/runs/52845130017), workflow run #234, was **PENDING** when this checkpoint was recorded. Its head SHA is `a1a80da38c961c61d0ab57ae192ab9aa0af57f46`.
- Security CI run [52845130596](https://github.com/bowoheru37-crypto/ForPrompt/actions/runs/52845130596), workflow run #70, was **PENDING** on the same exact SHA.
- Earlier runs from intermediate commits were cancelled by subsequent pushes and are not counted as passes. Do not claim implementation validation until both latest exact-source workflows finish successfully.

### Verified integration gap — custom provider routing
- `ForgeViewModel.activeProviderId` is a persisted selected-profile preference; inspected generation call sites still invoke `GeminiService` directly.
- `IntegrationsClient` has endpoint/model-list connectivity testing, but no verified end-to-end chat-completion routing path is connected to generation.
- UI disclosure was added to prevent the selected custom profile from being mistaken for the active generation backend.
- Actual OpenAI-compatible request/response adapter, secure key handoff, local Ollama handling, bounded output, cancellation/retry semantics, streaming UX and integration tests remain pending. Do not label custom-provider generation complete.

### Remaining P0/P1 acceptance
- Confirm both current exact-source workflows pass; repair any failures and rerun on the repaired SHA.
- Add full behavior tests for brain retrieval ordering/relevance, user/account isolation and retrieved-content injection resistance beyond boundary encoding.
- Implement and verify real custom-provider routing before claiming generation support.
- Complete live Firebase/provider E2E, account switching, offline queue/reconnect, endpoint/redirect adversarial matrix, file rollback/archive tests and vault lifecycle tests.
- Complete physical itel A70 profiling, API 24/25 + Maestro, residual manual SAST/license/provenance review, and required branch-check governance.

**Disposition:** keep issue #1 open. Keep work on the integration branch and do not promote to `main` until the mandatory gates are evidenced and repository-owner authorization is explicit.


## 2026-12-31 — P0 custom-provider text routing implementation checkpoint

### Branch and baseline
- Implementation source snapshot: `c3396f5321ed93e0c8553940e02d363c3688eeb7` on `integration/forprompt-comprehensive-audit`.
- At the source snapshot, integration was **315 ahead / 0 behind** `main`; merge base was `ffe58302e0efd9139029c04d5ac4bb5ade87f076`. Main was not changed.
- Two branches remain; both report `protected=false`. Issue #1 remains the only open issue; no open PRs.

### Implemented — custom-provider text generation
- `IntegrationsClient.completeProviderChat` now sends OpenAI-compatible `/chat/completions` requests with bounded request and response handling, validated roles/model IDs, bounded message count and aggregate input, a fixed output-token cap, and parsed assistant text.
- Remote provider endpoints continue through HTTPS-only/public-address DNS policy; local Ollama is restricted to `localhost:11434/v1` and the loopback-only DNS client. Redirects remain disabled. Dedicated bounded call/read timeouts apply to the completion call.
- `ForgeViewModel` validates selected provider connector kind, enabled state, owner UID and model ID before use. API credentials are loaded only from the owner-scoped Android Keystore vault and are sent only to the selected endpoint in the Authorization header. No credential is written into Firestore or logged.
- Text-only paths now route through the selected provider: Studio/one-prompt forge, Chat, Web/Game, TTS script, storyboard text, Codex generation/refinement, Skills pipeline and runtime code-fix. The actual model ID is recorded with saved text projects/chat messages.
- Provider failures do not silently switch to Firebase. Selecting Search mode or sending media attachments while a custom provider is active is explicitly rejected; image generation, multimedia analysis, music composition and other multimodal features remain on Firebase AI Logic. External completions currently return a completed response rather than token-by-token streaming.
- Disabling or deleting the active provider resets routing to Firebase AI Logic. Provider UI disclosures now explain supported scope and that prompts/recent chat history are sent to the selected endpoint; users should review that endpoint's privacy and retention terms.

### Regression coverage and CI status
- Added `app/src/test/java/com/example/data/network/ProviderChatProtocolTest.kt` for request shape/roles, disabled streaming, invalid model/role/blank input, message-count/input budgets, response parsing and missing/empty/oversized response rejection.
- Android CI #245: [run 52873354471](https://github.com/bowoheru37-crypto/ForPrompt/actions/runs/52873354471), source SHA `c3396f5321ed93e0c8553940e02d363c3688eeb7`. Status at this checkpoint: **in progress**.
- Security CI #81: [run 52873354783](https://github.com/bowoheru37-crypto/ForPrompt/actions/runs/52873354783), same source SHA. Status at this checkpoint: **pending**.
- Do not count the new implementation as validated until both exact-source workflows complete successfully. Older CI success on `93a82a5...` remains valid only for that earlier source snapshot.

### Acceptance still open
- Live provider contract tests against supported provider/free-tier accounts, credential rejection/rotation and rate-limit behavior.
- Firebase multimodal/search flows and account switching/offline behavior on configured non-production Firebase.
- Physical itel A70 performance/thermal/RAM/GC/jank/process-death telemetry; API 24/25 and Maestro journeys; expanded DNS/SSRF/metadata/archive/vault adversarial matrix; manual SAST/license/provenance review; production identity/signing and branch protection/required checks.

**Disposition:** P0 provider routing implementation is committed on the integration branch, but exact-source CI and real provider/device acceptance remain pending. Keep Issue #1 open. Do not promote to `main` until all required evidence is recorded and explicit owner authorization is present. No force-push, history rewrite, branch deletion, source-file deletion or main promotion was performed.
