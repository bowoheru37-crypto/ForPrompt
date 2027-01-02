# FP-16 — R8/resource-shrink and release artifact baseline

Status: OPEN. No release shrink or signed production artifact is claimed.
Reviewed source snapshot: 69a9640eea9a16f5e65344df56a04f233f4808f1.
Android CI: 52949931948 (in progress at review); Security CI: 52949932516 (success).

## Current configuration evidence

- app/build.gradle.kts: release isMinifyEnabled=false.
- app/build.gradle.kts: no isShrinkResources=true setting.
- app/proguard-rules.pro contains only template comments; no project-specific keep rules.
- No baseline profile file or profile generation workflow was found in the repository tree.
- Release tasks fail closed unless KEYSTORE_PATH, STORE_PASSWORD, KEY_PASSWORD and a real keystore file are provided by the build environment.
- The current Android workflow's signing-guard test validates failure without secrets; it is not a signed release build.
- Debug APK artifact 18323373237 from run 52949931948 is 32,177,130 bytes (debug artifact only; not a release size baseline).

## Disposition

R8 and resource shrinking are not enabled. This is a measurable configuration gap, not a failed test. Do not enable blindly: Room/KSP generated access, Moshi reflection/codegen, Firebase, WebView JavaScript interface and other runtime lookups need a keep-rule audit and release smoke coverage first.

## Required next steps

1. Identify all reflection/serialization/Room/WebView entry points and derive narrow keep rules.
2. Enable minification/resource shrinking only in a dedicated code commit with tests.
3. Add a CI-only ephemeral signing setup for non-production release validation if authorized by repository policy; never call it production signing.
4. Produce release APK/AAB size, DEX method/resource reports, R8 mapping and warnings.
5. Run release smoke tests and compare behavior to debug; preserve mapping artifacts securely.

Keep FP-16 OPEN until release shrink and artifact reports are verified on exact SHA.

## Local workspace Pass 30 keep-rules update — 2027-01-02

- Audited all reflection/serialization/Room/WebView entry points in `app/src/main/java` (20 hits: 6 `@Keep` Firestore DTOs, 6 Room `@Entity`, 6 `@Dao`, 1 `@Database`, 1 anonymous `@JavascriptInterface` `ForgeBridge` in `JsWasmSandboxRunner.kt`).
- Replaced empty template comments in `app/proguard-rules.pro` with narrow, evidence-based keep rules (`SourceFile,LineNumberTable` + `-renamesourcefileattribute SourceFile`, `@android.webkit.JavascriptInterface`, `@androidx.annotation.Keep` DTOs + `@DocumentId`/`@ServerTimestamp`, Room `RoomDatabase`/`*_Impl`, and OkHttp optional warnings).
- Intentionally kept `isMinifyEnabled = false` in `app/build.gradle.kts` because release builds require owner-controlled signing secrets (`:app:assembleRelease` and `:app:bundleRelease` verified fail-closed).
- Also noted: `firebase-appcheck-debug` is declared as `implementation` (runtime-gated by `BuildConfig.DEBUG` in `AppCheckInit.kt`); owner may split `src/debug`/`src/release` if stripping debug App Check bytecode from release builds is desired.

