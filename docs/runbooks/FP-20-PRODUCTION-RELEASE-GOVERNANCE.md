# FP-20 — production release and repository governance runbook

Status: BLOCKED_EXTERNAL until owner-controlled identity, signing, GitHub policy and distribution evidence are supplied.
No production credentials or repository settings are changed by this runbook.

## Preconditions
- Owner confirms final Android application ID, display name, signing identity, versioning policy, minimum/target SDK and distribution channel (Google Play or owner-selected alternative).
- Record exact source SHA and successful exact-SHA Android + Security workflow run IDs. All mandatory code gates must be green before release assembly.
- Release keystore and passwords remain in owner-controlled secure secret storage. Never commit, upload to issue comments, or print them in CI logs.
- Confirm signing key backup/recovery and access policy outside the repository.

## Procedure
1. Verify final application identity across Gradle namespace/applicationId, manifest, Firebase Android app registration, OAuth SHA-1/SHA-256 fingerprints and distribution listing.
2. Build the release APK/AAB from the exact accepted source SHA using external signing secrets. Verify signature with apksigner and record certificate SHA-256, package/version, APK/AAB SHA-256 and build provenance.
3. Verify R8 and resource shrinking outputs, mapping file retention, Room schema/runtime reflection behavior and startup smoke test on a release-signed artifact. Do not publish mapping files publicly.
4. Verify both main and integration/forprompt-comprehensive-audit have owner-approved branch protection/rulesets: PR required, required Android and Security checks, no force-push, no deletion, and restricted bypass. Record exact settings and ruleset IDs. Do not change settings as part of this audit without owner authorization.
5. Verify a PR from integration to main is draft until all code gates and CI are green. Review full diff and external blocked gates. Do not merge without explicit owner authorization and per-gate evidence or written per-gate risk acceptance.
6. Publish only through the owner-selected distribution channel. Verify uploaded artifact identity/signature and staged installation/update/rollback behavior. Keep release notes and provenance.

## Acceptance criteria
- Final application identity matches Firebase/OAuth and distribution listing.
- Release APK/AAB signature verifies against the owner-confirmed certificate; no signing secret appears in repository, artifacts, logs or issue comments.
- Exact-SHA Android and Security workflows are successful and required by branch protection.
- Both branches' governance settings are verified from GitHub, not inferred from UI or local config.
- Release artifact SHA-256, signature certificate fingerprint, version code/name and provenance are recorded.
- Distribution upload/install/update smoke test is evidenced.
- No production merge or release occurs without explicit owner authorization.

## Required evidence
Record source SHA, workflow run IDs and job conclusions, release artifact hashes, apksigner verification output, certificate fingerprint, redacted build provenance, application ID/version, ruleset/branch-protection evidence, distribution track/release ID and install/update smoke-test results. Never attach keystore files or secrets.

## Result recording
The owner/release operator records evidence and approvals in Issue #1. Keep FP-20 BLOCKED_EXTERNAL until every mandatory criterion is verified. A successful fail-closed signing guard is not proof of a signed production release.
