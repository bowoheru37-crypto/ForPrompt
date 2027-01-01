# Security Policy

## Supported scope

Security reports are welcome for the current source in the default `main` branch of Forge Studio / ForPrompt.

## Reporting a vulnerability

Please use GitHub's private vulnerability reporting feature for this repository when it is enabled. If private reporting is unavailable, contact the repository maintainer privately through a verified contact channel listed on the maintainer's GitHub profile.

Do not disclose exploit instructions, API keys, access tokens, private Firebase configuration, signing credentials, or personal data in a public issue.

## Include in a report

- A concise description and potential impact.
- Affected version, commit SHA, Android API level, and device where relevant.
- Reproduction steps that do not expose real user data or credentials.
- Minimal logs or proof-of-concept material with secrets and personal data removed.
- Any suggested mitigation, if known.

## Response expectations

The maintainer will assess reproducibility, severity, affected components, and a suitable remediation plan. No fixed response or remediation SLA is promised by this policy.

## Security design references

See [Security architecture](docs/SECURITY.md) for implemented controls and [Testing](docs/TESTING.md) for validation boundaries. Security controls reduce risk; they are not a guarantee that the application is vulnerability-free.
