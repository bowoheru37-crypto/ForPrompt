# Forge Studio — On-device Diagnostics Runbook

## Purpose

The Hub screen provides one **RUN ALL DIAGNOSTICS** action for non-invasive checks that can be performed by the installed Android application itself. It writes a ZIP evidence bundle without requiring broad storage permissions.

## Build and source identity

- Use the debug APK produced by the Android CI run for the exact source commit under test.
- CI builds set `BuildConfig.SOURCE_REVISION` from `GITHUB_SHA`; the report records this value at `app.sourceRevision`.
- A local build without `GITHUB_SHA` records `unknown`. Do not treat it as evidence for a GitHub commit.
- Verify the report's source revision equals the workflow run's `head_sha` before combining it with CI reports.

## Run on device

1. Install the debug APK from the matching successful Android CI artifact.
2. Launch Forge Studio and open **Hub**.
3. Scroll to **Diagnostics & Quality Assurance**.
4. Tap **RUN ALL DIAGNOSTICS** once and wait for completion.
5. Confirm the UI reports a saved location, counts, and the ZIP SHA-256.
6. Open the reported location and retain the ZIP unchanged as the original device evidence.

## Export location

- Android 10/API 29 and newer: `Downloads/ForgeStudio/Diagnostics/`.
- Android 7/API 24 through Android 9/API 28: app-specific external Documents storage under `Android/data/com.aistudio.forgestudio.kvrpzx/files/Documents/Diagnostics/` (or the app-private internal Documents fallback when external app storage is unavailable).
- No `READ_EXTERNAL_STORAGE`, `WRITE_EXTERNAL_STORAGE`, or all-files access permission is requested.

## ZIP contents

| File | Purpose |
|---|---|
| `Complete_Test_Report.html` | Human-readable result table |
| `test-results.json` | Structured check results, device profile, build identity, duration and summary |
| `execution-log.txt` | Plain-text execution record |
| `performance-metrics.json` | Memory/heap snapshot and run duration |
| `security-audit.json` | Scope declaration and explicit status of checks not executable by the app |
| `acceptance-summary.md` | Compact acceptance status |
| `SHA256SUMS.txt` | SHA-256 digest for each included file except the manifest itself |

The UI also displays a SHA-256 digest of the completed ZIP. Preserve it with the archive when transferring evidence.

## Status interpretation

- `PASS`: the named local check completed successfully.
- `WARN`: a check completed but reported a constrained or unavailable condition (for example, no validated network).
- `INFO`: an informational measurement, not a pass/fail acceptance gate.
- `FAIL`: a local check failed.
- `NOT_RUN`: the check requires an external CI runner or tool unavailable to a normal installed app.
- `NOT_CAPTURED`: no screenshot was collected by the in-app runner.

A report with zero local failures does **not** establish full product acceptance or absence of ANR, OOM, leaks, thermal throttling, or security defects.

## What the APK does not run

The app cannot execute its own Gradle/Robolectric suite, Android instrumentation, Maestro journeys, Gitleaks, MobSFScan/SAST, OSV or dependency-lock validation. These must be collected from GitHub Actions and matched to the report's exact `sourceRevision`. CI artifacts are separate from the on-device ZIP.

The app intentionally does not capture a full-window screenshot because Hub/workspace/account content may be private. Maestro screenshots from CI are the supported automated UI evidence; verify their names, contents and exact source SHA separately. The on-device ZIP currently does not contain screenshots.

## Privacy and safety

The runner checks only app/device metadata and non-invasive system state. It does not export account email, Firebase credentials/tokens, API keys, workspace content, project files, or arbitrary logcat. It performs a short write/read/delete probe only in the app's private cache directory. The APK digest is computed by streaming the installed APK file.

## Device acceptance still required

Run the exact CI APK on a physical itel A70-class device and record:
- app install/launch and Hub navigation;
- single-tap completion, output archive readability and checksum verification;
- repeated-run behavior and cleanup;
- memory/GC, frame pacing, battery and thermal behavior under normal app workloads;
- low-storage and offline conditions;
- API compatibility and process-death/recovery behavior.

Do not convert a hosted emulator result into a physical-device PASS. Record device model, Android build, app source revision, test date, observed metrics and attached evidence. Keep Issue #1 open until these external gates are completed.
