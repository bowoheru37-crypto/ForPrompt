# Security architecture and threat boundaries

## Security objectives

Forge Studio handles local projects, prompts, provider credentials, cloud records, imported archives, repository URLs, and executable code previews. Its security design aims to protect user data, prevent unsafe network access, bound untrusted inputs, and isolate code execution paths.

## Local secrets

- Optional third-party provider credentials are encrypted using Android Keystore AES-256-GCM.
- Vault files and local database artifacts are excluded from configured cloud backup/device-transfer paths.
- Credential copy operations mark sensitive clipboard content where supported by Android.
- Secrets must not be written to source, logs, reports, screenshots, or repository documentation.

The vault protects stored credentials at rest within the limits of Android Keystore and device security. It does not make a compromised or rooted device risk-free.

## Authentication and data ownership

- Local guest data is stored under a separate local workspace identity.
- Cloud operations require an authenticated cloud authorization state.
- Anonymous Firebase authentication is not part of the intended app flow.
- Room entities use owner-scoped identity keys and scoped deletion.
- Firestore rules and model update allowlists enforce owner access and protect immutable fields.

Never treat Firebase app initialization as proof of user sign-in. Verify authenticated UID, authorization state, and remote read-back independently.

## Network and SSRF controls

Endpoint policy and guarded HTTP clients are intended to:
- Require HTTPS for remote endpoints.
- Allow HTTP only for strict loopback development endpoints.
- Reject private, link-local, metadata, reserved, and unsafe address ranges.
- Validate DNS answers and block mixed public/private results.
- Reject loopback spoofing and IPv6 mapped/private edge cases.
- Validate redirect destinations per hop.
- Reject embedded URL credentials and unsafe host forms.
- Bound response-body reads.

When adding a network client, reuse the canonical endpoint policy and guarded client helpers. Do not create a parallel weaker URL validator.

## Runtime and content isolation

- JavaScript/WASM previews run in a restricted WebView.
- Pure-Kotlin interpreters enforce input, collection, nesting, output, and execution limits.
- Archive and workspace import paths enforce size/path validation, including traversal protections.
- Android Dynamic Code Loading APIs are prohibited by the current CI policy.
- Broad shared-storage permissions are avoided in favor of SAF and Photo Picker.

These controls reduce attack surface but do not establish that all possible malicious content or vulnerabilities are eliminated.

## CI security checks

The Android workflow includes static checks for credential-like strings, anonymous sign-in calls, Dynamic Code Loading APIs, unbounded OkHttp body reads, Kotlin force unwraps, and broad storage/cleartext configuration.

Static scans are useful guardrails, not a substitute for dependency scanning, dynamic testing, threat modeling, code review, or independent security assessment.

## Reporting a vulnerability

Use the private reporting route described in the repository-root [Security Policy](../SECURITY.md). Do not publish exploit details or secrets in public issues before maintainers have had a chance to assess the report.
