# FP-08 — MobSFScan manual triage

- Repository: bowoheru37-crypto/ForPrompt
- Source SHA scanned: 69a9640eea9a16f5e65344df56a04f233f4808f1
- Security workflow: 52949932516 — SUCCESS
- SARIF artifact: 18324060547 (forprompt-mobsfscan-sarif, 6,882 bytes)
- SARIF results reviewed: 39 across 12 rule IDs
- Review date: 2026-12-31
- Scope: static finding triage only; this is not a penetration test or proof of zero defects.

## Summary

| Rule | Count | Triage | Rationale / residual |
|---|---:|---|---|
| android_kotlin_logging | 24 | FALSE POSITIVE | Inspected all reported locations in AppCheckInit, AuthManager, FirestoreErrorHandler, SecureKeyStore, GeminiService and ForgeViewModel. Logged values are fixed status text, operation/error class names or sanitized error codes; no raw credential, ID token, App Check debug token, exception message or user prompt is logged at the reported locations. Recheck if logging statements change. |
| android_kotlin_sql_raw_query | 5 | FALSE POSITIVE | Findings are the fixed Room v1->v2 pending_deletions DDL and v2->v3 rebuild/copy/drop/rename statements. The interpolated table/column fragments come from a private hard-coded list in the migration, not user or remote input. No untrusted SQL identifier/value reaches these statements. |
| android_kotlin_webview | 1 | FALSE POSITIVE for remote privilege escalation; residual resource risk remains OPEN | JsWasmSandboxRunner intentionally executes local user code. The only JavascriptInterface method is done(json), which returns a bounded result; no Context, file or network capability is exposed. File/content access and universal file URL access are disabled; blockNetworkLoads=true; navigation is blocked; bridge output is capped; execution is time-bounded; cancellation removes the bridge and destroys the WebView. This is not evidence that arbitrary JS is a complete security sandbox. CPU/memory exhaustion and platform WebView vulnerabilities remain within FP-15/FP-17 and require device/resource testing. |
| android_manifest_allow_backup | 1 | TRUE POSITIVE / residual control gap | allowBackup=true is intentional, but the current rules exclude the vault preferences, cloned repositories and Room database/sidecars; ordinary app preferences and any other unexcluded app data remain eligible for backup. This broad scanner warning is not wholly false. Owner must decide whether to disable backup entirely or inventory/explicitly exclude every sensitive path. No change made without a proven data inventory and owner decision. |
| android_task_hijacking2 | 1 | FALSE POSITIVE | The sole exported activity is the launcher MainActivity, target SDK is 37, and its taskAffinity is explicitly empty. Security workflow task-hijacking triage passed on this exact scanned SHA. |
| android_manifest_domain_config_cleartext | 1 | FALSE POSITIVE for remote cleartext | Global cleartext is disabled. The only exception is exact host localhost with includeSubdomains=false for the local Ollama endpoint; RemoteEndpointPolicy requires the exact localhost:11434/v1 form and guarded loopback DNS. No remote hostname is granted cleartext. |
| android_root_detection | 1 | FALSE POSITIVE as a security defect | Root detection is an optional defense-in-depth signal, not an authorization boundary. No sensitive operation is granted solely because the device is unrooted. Production device-integrity policy remains an owner/product decision under FP-20. |
| android_safetynet | 1 | FALSE POSITIVE as a current implementation defect | SafetyNet is not a required control for this offline-first build; App Check is the current Firebase request-attestation mechanism. Production Play Integrity/App Check alignment must be confirmed under FP-19/FP-20. |
| android_prevent_screenshot | 1 | FALSE POSITIVE as a current defect | Screenshot blocking is not required for the current UI flows and would reduce usability for project previews/support. Vault and Room data are excluded from backup; this does not claim screenshots are impossible. |
| android_certificate_transparency | 1 | FALSE POSITIVE as a mandatory defect | CT enforcement is optional defense-in-depth and is not configured. TLS validation and endpoint restrictions are present. Reassess against the production endpoint and certificate operations model before release. |
| android_tapjacking | 1 | FALSE POSITIVE as a confirmed exploit | Scanner reports absence of a generic defense; no vulnerable privileged/payment confirmation flow was identified in the inspected manifest/UI entry points. Reassess if sensitive confirmation actions are introduced. |
| android_ssl_pinning | 1 | FALSE POSITIVE as a mandatory defect | Pinning is not enabled; normal platform TLS validation and strict endpoint/DNS policy are used. Pinning introduces certificate-rotation and availability risks and is not assumed to be universally safer. Reassess if the owner adopts a stable dedicated API origin and pin-rotation plan. |

## Evidence inspected

- app/src/main/java/com/example/data/local/ForgeDatabase.kt — both Room migration definitions.
- app/src/main/java/com/example/data/runtime/JsWasmSandboxRunner.kt — WebView bridge and execution lifecycle.
- app/src/main/java/com/example/ui/components/CommonComponents.kt — HTML preview WebView settings and onRelease cleanup.
- app/src/main/AndroidManifest.xml — exported activity, taskAffinity and allowBackup.
- app/src/main/res/xml/backup_rules.xml and data_extraction_rules.xml — backup exclusions.
- app/src/debug/res/xml/backup_rules.xml and data_extraction_rules.xml — debug-only all-SharedPreferences exclusion.
- app/src/main/res/xml/network_security_config.xml and RemoteEndpointPolicy.kt — localhost-only cleartext policy.
- All 24 logging finding locations listed in artifact 18324060547.

## Required follow-up

1. FP-08 is BLOCKED-EXTERNAL because the release backup policy requires an explicit repository-owner decision. The debug variant is already hardened: backup is disabled and all SharedPreferences are excluded. The release/main variant intentionally retains allowBackup=true; its legacy and Android 12+ cloud-backup rules exclude the provider vault, cloned repositories and Room DB files/sidecars, while Room remains eligible for device transfer. Do not silently change user backup behavior.

## Owner decision and exact manual closure steps

**Evidence required:** an owner-approved backup/restore policy; a complete release data-path inventory; merged release manifest and resource evidence; regression-test output for the chosen policy; and, if backup remains enabled, a non-production backup/restore test showing excluded secrets and preserved intended user data.

1. Check out `integration/forprompt-comprehensive-audit` at the exact candidate SHA and record `git rev-parse HEAD`.
2. Inventory every persistent store and file path used by the release variant: Room database and sidecars, DataStore, SharedPreferences (including SDK-owned preferences), files, cloned repositories, caches, exported media, and any credential/token store. For each, record owner scope, data classification, whether it is user-recoverable, and intended cloud-backup/device-transfer behavior.
3. Build the release manifest/resources without signing or distributing an APK: `./gradlew --no-daemon :app:processReleaseMainManifest :app:processReleaseResources`. Inspect the merged release manifest and merged `backup_rules.xml` / `data_extraction_rules.xml`; record the exact output paths and SHA-256 hashes. Confirm debug-only overrides are not merged into release.
4. Repository owner chooses and records one policy:
   - **Disable backup:** set release `android:allowBackup="false"` and explicitly accept that cloud restore/device transfer will not preserve app data; or
   - **Selective backup:** keep backup enabled, explicitly exclude every device-bound secret/token and sensitive local-only path from both legacy cloud backup and Android 12+ cloud backup/device transfer, and explicitly list the user data permitted for restore/transfer.
5. Implement only the approved option on the integration branch. Extend `BackupPolicyTest` to validate the merged release policy as well as debug policy; do not weaken current debug exclusions or vault protections.
6. Run `./gradlew --no-daemon :app:testDebugUnitTest :app:processReleaseMainManifest :app:processReleaseResources`, inspect the merged outputs, and run the relevant Android backup/restore acceptance on a non-production install with a disposable account and data set. Record device/API, backup transport, commands, results and hashes.
7. Re-run exact-head Android and security workflows. Attach the policy decision, data-path matrix, merged-manifest/resource evidence, test reports and backup/restore evidence to Issue #1.

Until steps 1–7 are complete and the owner decision is recorded, keep FP-08 BLOCKED-EXTERNAL. No release backup setting is changed in this checkpoint.
2. FP-15/FP-17 must verify WebView renderer/resource behavior under low-RAM and cancellation/process-death conditions.
3. FP-19/FP-20 must confirm App Check/Play Integrity and production TLS/attestation choices.
4. Any change must add a reproducing regression test first and be validated on exact source SHA.

No source files were modified by this triage. The SARIF artifact and run ID are the evidence for the scanner input; manual conclusions are based on the exact files listed above.
