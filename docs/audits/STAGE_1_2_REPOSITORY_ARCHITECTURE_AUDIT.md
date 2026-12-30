# Stage 1–2 Repository Inventory and Architecture Audit

- Audit date: 2026-12-29
- Repository: `bowoheru37-crypto/ForPrompt`
- Working branch: `integration/forprompt-comprehensive-audit`
- Audited branch head: `42ecbfecc7ce57ff82b808a260b20c3b34b42522`
- Base tree: complete Git recursive tree response, `truncated=false`
- Scope: Stage 1 repository inventory and Stage 2 architecture/dependency/integration audit.
- Status: **Stage 1 inventory complete; Stage 2 static audit complete with runtime/build compatibility explicitly unverified.**

## 1. Executive result

The repository is an Android-first Forge Studio application, not a conventional web-only ForPrompt codebase. The tracked tree contains **80 files and 46 directories (126 tree entries)**. It has one Gradle application module (`:app`), Kotlin/Jetpack Compose UI, Firebase Auth/App Check/AI/Firestore integration, Room local persistence, DataStore preferences, a device-local encrypted provider-key vault, GitHub repository import, webhook/provider HTTP integrations, a bundled Visual Lexicon asset, and a small Firestore rules test suite.

The recursive Git tree was returned with `truncated=false`. The working branch points to the audited base commit above; no implementation commit has been made during these two stages. The issue tracking comment was updated with branch governance and stage acceptance gates.

Repository-level gaps confirmed from the complete tree:
- No root `README.md`.
- No `.github/` directory or GitHub Actions workflow files.
- No Gradle wrapper executable/scripts (`gradlew`, `gradlew.bat`) in the tracked tree; only `gradle/wrapper/gradle-wrapper.properties`.
- No `google-services.json` in the tracked tree. Runtime Firebase configuration must therefore be supplied by the build environment or AI Studio generation workflow; this was not validated at runtime.
- No root Node manifest/lockfile despite `firestore.test.js` requiring Node packages.
- Only two placeholder-level local unit/Robolectric tests and one basic instrumented app-context test; Firestore rules tests exist separately but are not wired into a reproducible repository CI workflow.

## 2. Complete tracked-file inventory

### Root and build/configuration
- `.env.example`
- `.gitignore`
- `build.gradle.kts`
- `settings.gradle.kts`
- `gradle.properties`
- `gradle/libs.versions.toml`
- `gradle/wrapper/gradle-wrapper.properties`
- `metadata.json`
- `firebase.json`
- `firebase-blueprint.json`
- `firestore.rules`
- `firestore.test.js`

### Android module/build
- `app/.gitignore`
- `app/build.gradle.kts`
- `app/proguard-rules.pro`
- `app/src/main/AndroidManifest.xml`

### Android assets, resources and visual data
- `app/src/main/assets/visual_lexicon_v2.json`
- `app/src/main/res/drawable/ic_forge_logo.jpg`
- `app/src/main/res/drawable/ic_launcher_background.xml`
- `app/src/main/res/drawable/ic_launcher_foreground.xml`
- `app/src/main/res/drawable/img_auth_backdrop.jpg`
- `app/src/main/res/drawable/img_studio_hero.jpg`
- `app/src/main/res/font/inter.ttf`
- `app/src/main/res/font/jetbrains_mono.ttf`
- `app/src/main/res/font/space_grotesk.ttf`
- `app/src/main/res/mipmap-anydpi-v26/ic_launcher.xml`
- `app/src/main/res/mipmap-anydpi-v26/ic_launcher_round.xml`
- `app/src/main/res/mipmap-hdpi/ic_launcher.png`
- `app/src/main/res/mipmap-hdpi/ic_launcher_round.png`
- `app/src/main/res/mipmap-mdpi/ic_launcher.png`
- `app/src/main/res/mipmap-mdpi/ic_launcher_round.png`
- `app/src/main/res/mipmap-xhdpi/ic_launcher.png`
- `app/src/main/res/mipmap-xhdpi/ic_launcher_round.png`
- `app/src/main/res/mipmap-xxhdpi/ic_launcher.png`
- `app/src/main/res/mipmap-xxhdpi/ic_launcher_round.png`
- `app/src/main/res/mipmap-xxxhdpi/ic_launcher.png`
- `app/src/main/res/mipmap-xxxhdpi/ic_launcher_round.png`
- `app/src/main/res/values/colors.xml`
- `app/src/main/res/values/firebase_applet_config.xml`
- `app/src/main/res/values/strings.xml`
- `app/src/main/res/values/themes.xml`
- `app/src/main/res/xml/backup_rules.xml`
- `app/src/main/res/xml/data_extraction_rules.xml`

### Kotlin application, core, data and UI
- `app/src/main/java/com/example/MainActivity.kt`
- `app/src/main/java/com/example/core/AppCheckInit.kt`
- `app/src/main/java/com/example/core/AuthManager.kt`
- `app/src/main/java/com/example/core/FirestoreErrorHandler.kt`
- `app/src/main/java/com/example/core/SecureKeyStore.kt`
- `app/src/main/java/com/example/data/Models.kt`
- `app/src/main/java/com/example/data/ai/AudioEngine.kt`
- `app/src/main/java/com/example/data/ai/GeminiService.kt`
- `app/src/main/java/com/example/data/deploy/DeployTemplates.kt`
- `app/src/main/java/com/example/data/github/GitHubRepoCloner.kt`
- `app/src/main/java/com/example/data/io/WorkspaceBundleIo.kt`
- `app/src/main/java/com/example/data/local/ForgeDatabase.kt`
- `app/src/main/java/com/example/data/network/IntegrationsClient.kt`
- `app/src/main/java/com/example/data/repository/ForgeRepository.kt`
- `app/src/main/java/com/example/data/visual/VisualLexicon.kt`
- `app/src/main/java/com/example/ui/ForgeViewModel.kt`
- `app/src/main/java/com/example/ui/components/CommonComponents.kt`
- `app/src/main/java/com/example/ui/components/SyntaxHighlighter.kt`
- `app/src/main/java/com/example/ui/screens/BrainScreen.kt`
- `app/src/main/java/com/example/ui/screens/ChatScreen.kt`
- `app/src/main/java/com/example/ui/screens/CodexScreen.kt`
- `app/src/main/java/com/example/ui/screens/CreateScreen.kt`
- `app/src/main/java/com/example/ui/screens/HubScreen.kt`
- `app/src/main/java/com/example/ui/screens/PluginsGitHubScreen.kt`
- `app/src/main/java/com/example/ui/screens/ProvidersScreen.kt`
- `app/src/main/java/com/example/ui/screens/SkillsScreen.kt`
- `app/src/main/java/com/example/ui/screens/StudioScreen.kt`
- `app/src/main/java/com/example/ui/theme/Color.kt`
- `app/src/main/java/com/example/ui/theme/Theme.kt`
- `app/src/main/java/com/example/ui/theme/Type.kt`

### Tests and public assets
- `app/src/test/java/com/example/ExampleUnitTest.kt`
- `app/src/test/java/com/example/ExampleRobolectricTest.kt`
- `app/src/test/resources/robolectric.properties`
- `app/src/androidTest/java/com/example/ExampleInstrumentedTest.kt`
- `public/assets/aistudio/QEngine-Visual-Lexicon-v2__2__ba34b79e.md`
- `public/assets/aistudio/QEngine-Visual-Lexicon-v2__3__ba34b79e.md`
- `public/assets/aistudio/visualLexicon__3_.ts_dde1cd39.txt`

The two QEngine Visual Lexicon Markdown paths have the same Git blob SHA (`f93b841bb0251d8f5567c6bb23439e492a2a081e`) and identical tracked size. They are duplicate content under separate paths, not proven safe to remove. They remain untouched; consolidation requires checking references and user intent in a later change.

## 3. Architecture map

| Layer | Verified components | Responsibility / boundary |
|---|---|---|
| App entry and shell | `MainActivity.kt`, Compose screens/components/theme | App Check initialization, Firebase auth-state observation, local guest workspace selection, responsive navigation, screen composition |
| Core identity/security | `AuthManager.kt`, `AppCheckInit.kt`, `SecureKeyStore.kt`, `FirestoreErrorHandler.kt` | Google Credential Manager/Firebase Auth, App Check provider selection, Android Keystore AES-GCM API-key storage, Firestore error mapping |
| Domain/data contracts | `Models.kt`, `firebase-blueprint.json`, `firestore.rules` | Project/message/brain/connector/deploy record data structures and cloud validation |
| Local persistence | `ForgeDatabase.kt`, Room entities in `Models.kt`, DataStore in `SecureKeyStore.kt` | Offline cache and user preferences; encrypted key vault uses separate SharedPreferences |
| Repository/sync | `ForgeRepository.kt` | Room-first observable state and user-scoped Firestore CRUD/snapshot synchronization |
| AI/media | `GeminiService.kt`, `AudioEngine.kt`, Visual Lexicon JSON + `VisualLexicon.kt` | Firebase AI streaming/generation, media/audio utilities, visual prompt term selection |
| Network/connectors | `IntegrationsClient.kt` | GitHub metadata/README lookup, OpenAI-compatible endpoint checks, webhook delivery |
| GitHub import/editor | `GitHubRepoCloner.kt`, `WorkspaceBundleIo.kt`, Codex/GitHub screens | Public repository ZIP import into private storage, safe text viewing, workspace bundle import/export |
| Deployment | `DeployTemplates.kt`, repository deploy records, Hub UI | Deployment templates and user-scoped saved deploy configuration |
| Verification | `firestore.test.js`, local/Robolectric/instrumented tests | Firestore rules tests plus minimal Android smoke tests |
| Public/static resources | `public/assets/aistudio/*` | Bundled public Visual Lexicon reference assets; no static site entry point or workflow is present in the tree |

## 4. Build and dependency baseline

Verified configuration:
- Gradle wrapper distribution: **Gradle 9.3.1** (properties only; wrapper scripts/JAR not tracked).
- Android Gradle Plugin: **9.1.1**.
- Kotlin plugin: **2.4.21**.
- KSP: **2.3.14**.
- Compose BOM: **2026.06.01**.
- Room: **2.7.0**.
- Firebase BOM: **35.1.0**.
- Google Services Gradle plugin: **4.5.0**.
- Secrets Gradle plugin: **2.0.1**.
- Coroutines: **1.10.2**.
- Retrofit: **2.12.0**; OkHttp: **4.10.0**; Moshi: **1.15.2**.
- Coil Compose: **2.7.0**; DataStore Preferences: **1.1.7**; Robolectric: **4.16.1**.
- Android namespace: `com.example`; application ID: `com.aistudio.forgestudio.kvrpzx`.
- `minSdk=24`, `targetSdk=37`, `compileSdk=37`.
- Java source/target compatibility: 11.
- Compose, BuildConfig, KSP Room/Moshi processors enabled.
- Release minification is disabled. Release signing reads environment variables, but falls back to `${rootDir}/my-upload-key.jks` and fixed alias `upload`. No keystore is in the tree, and `.gitignore` does not explicitly ignore `*.jks` or `my-upload-key.jks`.
- Google Services missing-config strategy is WARN; no `google-services.json` is tracked.

**Compatibility conclusion:** versions and declarations have been inventoried, but AGP/Gradle/Kotlin/KSP/JDK/SDK compatibility is **not certified** until a clean Gradle sync and debug/release builds run in a supported JDK/Android SDK environment. This session's container cannot resolve `github.com` (DNS failure), and the repository has no wrapper scripts to run a self-contained build. No build/test result is claimed.

## 5. Architecture, integration and security findings

Severity here is a static-audit priority, not a claim that an exploit has been reproduced.

### P1 — destructive Room schema fallback
`ForgeDatabase.kt` is schema version 1, has `exportSchema=false`, and calls `.fallbackToDestructiveMigration()`. A future schema mismatch can erase the local offline database. There is no migration history or schema snapshot in the repository. Add explicit migrations and schema export before changing the schema; verify backup/recovery behavior.

### P1 — cloud snapshot deletion reconciliation
Each of the five Firestore snapshot listeners in `ForgeRepository.kt` maps and upserts non-empty snapshots into Room, but the observed code does not reconcile deleted cloud documents or clear the local synced subset when a snapshot becomes empty. A remote deletion can therefore leave stale local records. Review per-entity write/delete flows and add regression tests for empty snapshots, remote deletes, and pending local edits before altering sync behavior.

### P1 — repository import replacement is not atomic
`GitHubRepoCloner.cloneRepository()` removes the existing target directory before extraction finishes. A malformed/oversized archive or I/O failure after deletion can destroy the previous usable clone. Extraction also stops when `MAX_FILES=450` is reached and returns a summary without explicitly marking truncation/partial import. Use a staging directory, validate the full extraction, then promote atomically; return a clear failure/partial status when limits are hit.

### P1 — cloned-file path boundary needs root anchoring
`readFileText(repoId, relativePath)` checks the target against a canonical path derived from `File(reposRoot, repoId)`, but the inspected function does not first prove that the repo directory itself is a direct child of `reposRoot`. `listFiles(repoId)` similarly builds the directory from the caller-supplied ID without an explicit root-child check. If those IDs can be influenced by UI/import state, a traversal-style repo ID could move the validation root outside the clone root. Anchor repo IDs and resolved files to `reposRoot` and test traversal inputs. This is a code-review finding; exploitability depends on caller reachability and must be tested.

### P1 — webhook and provider endpoint network policy
`IntegrationsClient.sendWebhook()` and `testProviderEndpoint()` accept user-supplied HTTP/HTTPS destinations and make requests. The current scheme check does not block loopback, link-local, private, reserved, or metadata-service addresses, and redirects are not explicitly disabled for this client. Define a destination policy, validate DNS/IP resolution and redirects, and add SSRF regression tests. HTTPS-only should be considered for webhook delivery; any HTTP exception must be explicit and limited to safe local development if needed.

### P1 — backup policy is not explicit for credentials
The manifest sets `allowBackup=true`; backup and data-extraction XML files are template placeholders without explicit exclusions. The provider-key vault is in SharedPreferences and encrypted with an Android Keystore key, while other preferences/cache may also contain user data. Define backup/restore exclusions for the key vault and other sensitive state; verify Android 12+ cloud backup and device-transfer behavior. Do not assume ciphertext is safe to restore without the matching Keystore key.

### P1 — release signing and identity need release-gate validation
The release signing block uses environment-provided passwords but defaults the keystore path to a repository-root filename; no keystore exists in the audited tree and ignore rules do not cover all JKS files. Ensure release signing fails closed when required secrets are absent and document external secret provisioning. Confirm the intended namespace/application ID before release; `com.example` is generic and must not be changed without an explicit identity decision.

### P2 — Firebase config and App Check runtime dependency
`MainActivity` calls `configureAppCheck()` before UI. App Check selects Debug provider for debug builds and reCAPTCHA provider for release, reading the release site key from resources. Firebase Services plugin is configured to WARN when its JSON is missing, but no `google-services.json` is tracked. Validate that the actual build pipeline injects a valid Firebase config and that missing config fails gracefully rather than crashing at `FirebaseApp.initializeApp` or later Firebase singleton access. Never commit real private service credentials.

### P2 — auth entry is intentionally bypassed for local guest mode
`MainActivity.kt` observes Firebase auth state but the Google Sign-In gate is paused; unauthenticated users receive a `local_guest` workspace. `ForgeRepository.isCloudAuthorized` and `requireUserId()` check the active Firebase UID against the repository's user ID before cloud work. The separation is a sound starting boundary, but sign-in, sign-out, account switching, listener teardown, guest-to-user migration, and data isolation require end-to-end tests.

### P2 — rules and client contract require parity verification
`firestore.rules` uses default-deny, UID ownership checks, schema allowlists, size limits, and timestamp validation across projects/messages/brainItems/connectors/deployRecords. The tests cover unauthenticated denial, owner CRUD, cross-user isolation, schema checks and rejection of raw connector API keys. Validate all client map serializers and update/delete paths against these rules, including server timestamp behavior and the configured named Firestore database.

### P2 — test suite is not a meaningful app regression suite yet
Local unit test is arithmetic only; Robolectric checks that app_name is nonblank; instrumented test checks package name. Firestore tests are more substantive but depend on Node packages and an emulator; no package manifest/lockfile or CI workflow is present. Add reproducible commands, dependency lock, test matrix and workflows in a later implementation stage.

### P2 — dependency and resource efficiency
The app includes Material icons extended, Firebase AI, Firestore/Auth/App Check, Room, DataStore, Retrofit/OkHttp/Moshi, Coil, coroutines and test stacks. Several optional libraries are catalogued but commented out in the module. No usage-based dependency minimization or APK/RAM profiling was performed. Do not remove dependencies based only on catalog presence; map actual call sites and measure release size/startup/memory first. Release minification is currently off.

### P2 — Visual Lexicon duplicate reference assets
Two public Visual Lexicon Markdown paths share an identical blob SHA; the app also has a separate 56.7 KB JSON asset and Kotlin parser/selector. Determine canonical source and references before consolidation. No asset was deleted or renamed in this audit.

## 6. Stage 2 integration map and validation requirements

| Boundary | Current evidence | Required proof before implementation acceptance |
|---|---|---|
| UI → ViewModel → repository | Compose shell, `ForgeViewModel`, `ForgeRepository` present | screen-state, lifecycle, cancellation, error and account-switch UI tests |
| Room → Firestore | Room-first flows and UID-gated repository writes | round-trip, conflict, offline queue, remote deletion, empty snapshot, retry and migration tests |
| Firebase Auth → user data | Credential Manager and UID equality gate; rules enforce owner UID | login/logout/account-switch and cross-user emulator tests |
| Firebase App Check | Debug/reCAPTCHA provider setup in `AppCheckInit.kt` | debug/release startup with real configured test projects; missing-config behavior |
| AI → UI/persistence | Firebase AI streaming, failover, image/audio generation | cancellation, timeout, partial stream, provider failure, media-size and persistence tests |
| Provider key → HTTP | Android Keystore AES-GCM and custom endpoint calls | provider ID validation, key lifecycle, log redaction, URL/IP/redirect SSRF tests |
| GitHub API → clone storage | metadata API + ZIP import + ZIP-slip/cap checks | malformed archive, symlink/path, archive bomb, cap, atomic replacement, disk-full tests |
| Workspace import/export | `WorkspaceBundleIo.kt` exists | schema validation, zip-slip, size caps, rollback and round-trip tests |
| Visual Lexicon | bundled JSON + parser + public Markdown refs | schema integrity, duplicate-source provenance, deterministic selection and memory tests |
| CI/build/release | no workflow or wrapper scripts in tree | reproducible JDK/SDK setup, Gradle wrapper, lint/test/build/security gates, exact-SHA evidence |

## 7. Execution evidence and limitations

- GitHub repository metadata confirmed public repository and write permissions.
- Branch search confirmed `integration/forprompt-comprehensive-audit`.
- GitHub branch endpoint confirmed branch head `42ecbfecc7ce57ff82b808a260b20c3b34b42522`.
- Git recursive tree request returned all 126 entries, 80 blobs, `truncated=false`.
- Source/configuration files were fetched from the named branch and inspected, including Gradle files, app manifest, entry point, Room database, repository, auth, key vault, integrations client, GitHub cloner, Firebase rules/configuration and tests.
- GitHub combined commit status returned no statuses; push workflow-run query returned no runs for the audited SHA.
- Local `git ls-remote` was attempted but failed because this execution environment could not resolve `github.com`. No local Gradle sync, compilation, lint, unit test, emulator test, APK build or device profiling was executed.
- The issue #1 thread contains the stage-gate and reporting contract.

## 8. Stage gates

### Stage 1 — COMPLETE (static inventory)
- [x] Exact branch and head SHA confirmed.
- [x] Full recursive tree captured without truncation.
- [x] All tracked paths categorized.
- [x] Build/configuration, source, assets, tests and docs/workflow presence inventoried.
- [x] Missing repository-level build/docs/CI artifacts explicitly recorded.
- [x] Duplicate content identified without deletion.

### Stage 2 — COMPLETE (static architecture/dependency audit)
- [x] App/module architecture and layer ownership mapped.
- [x] Dependency/version catalog recorded.
- [x] Auth, App Check, Firestore rules, Room, DataStore and provider-key boundaries reviewed.
- [x] AI, network, GitHub import, workspace I/O, deployment and Visual Lexicon integration boundaries mapped.
- [x] Static findings assigned severity and concrete file paths.
- [x] Runtime/build/test compatibility limitations recorded.

### Not included in Stage 1–2 completion
- [ ] No code repair or production behavior change has been committed.
- [ ] No Gradle build, lint, unit, instrumented, Firestore emulator or device test has passed in this session.
- [ ] No PR has been opened and nothing has been merged to `main`.
- [ ] These are implementation/verification gates for subsequent stages, not implied by this static audit.

## 9. Recommended next sequence (Stage 3+)

1. Add reproducible wrapper/build and repository documentation; establish clean debug/release build on a known JDK/SDK matrix.
2. Write regression tests for clone atomicity/path containment, webhook SSRF policy, Room migration, Firestore snapshot deletion reconciliation, and credential backup exclusions.
3. Fix the P1 issues in small commits on the existing integration branch, preserving contracts and existing assets.
4. Validate Firebase config, Auth/App Check, rules/client parity, provider failure/cancellation and offline behavior.
5. Run low-memory/device profiling and complete the exact-head acceptance matrix before drafting any merge PR.

**No production source files were modified by this Stage 1–2 audit.**
