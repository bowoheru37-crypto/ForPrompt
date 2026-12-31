# FP-19 — Firebase non-production acceptance runbook

Status: BLOCKED_EXTERNAL until a real non-production Firebase project and operator evidence are available.
Scope: Google Sign-In, App Check, Firestore rules, account isolation, offline replay and conflict recovery for all five synchronized entity families.

## Preconditions
- Owner/Firebase administrator identifies a dedicated non-production project and approved test application identity.
- Confirm project ID, enabled Auth provider, App Check provider/enforcement mode, Firestore rules revision and live-vs-emulator target.
- Use two independent test accounts (A and B) and disposable test records. Record exact app SHA, APK SHA-256, Firebase project ID and rules revision.
- Use a test-only App Check debug token via secure local CI/operator secret storage. Remove/revoke it after the run.
- Never paste service-account keys, private keys, refresh tokens or App Check debug tokens into GitHub, issue comments or this report.

## Procedure
1. Test Google Sign-In success, cancellation, invalid/expired credential and sign-out. Confirm UI/session state follows the actual Firebase user.
2. Test App Check configured and missing-config paths. Missing configuration must fail closed or produce documented safe local-only behavior; it must not silently disable production enforcement.
3. Verify Firestore rules deny unauthenticated access and cross-account reads/writes. Account A must not read or mutate B's documents, and vice versa.
4. With A signed in, create/update/delete a record in each of five entity families: projects, messages, brain items, connectors and deploy records. Confirm server state and immutable userId/createdAt fields are preserved.
5. Go offline, make create/update/delete changes, force-stop/relaunch, reconnect and invoke Sync Now. Verify pending updates replay exactly once and deletion tombstones flush without resurrection.
6. Switch A -> B -> A while listeners and pending work exist. Verify old listeners/jobs are cancelled, no A data is shown to B, and B's writes use B's UID.
7. Exercise concurrent remote/local edits and server rejection. Verify deterministic conflict handling, bounded retry, visible failure state and recovery without data loss or duplicate records.
8. Remove Firebase config in a disposable build and verify documented safe local-only behavior with no crash, leaked credentials or infinite retry.

## Acceptance criteria
- 0 cross-account reads, writes, UI exposure or stale listener emissions.
- 0 unauthenticated or invalid-App-Check protected writes accepted by Firestore.
- All five entity families pass create/update/delete, offline replay and conflict/recovery cases.
- No deleted item is resurrected after tombstone replay; no acknowledged local edit is lost.
- Exactly one active sync job per ViewModel; old account listeners and callbacks are torn down on account switch/clear.
- Missing-config behavior is bounded, explicit and crash-free.
- Capture Firestore rules test results separately; emulator PASS alone does not satisfy live-project acceptance.

## Required evidence
Attach redacted Auth event/result screenshots, App Check request/metrics, Firestore rules revision and denied/allowed request evidence, per-entity before/after document snapshots, account-switch listener traces, offline queue/replay logs, conflict/recovery logs, exact source/APK SHA-256 and timestamps. Never attach credentials or personal production data.

## Result recording
Record each case, project ID, app identity, source SHA, APK SHA-256, rules revision, timestamps, outcome and artifact hashes in Issue #1. Keep FP-19 BLOCKED_EXTERNAL until Firebase administrator and reviewer confirm the complete live non-production evidence.
