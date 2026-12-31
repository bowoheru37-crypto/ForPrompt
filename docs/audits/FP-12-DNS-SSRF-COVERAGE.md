# FP-12 — DNS/SSRF adversarial coverage map

Status: OPEN. FP-D05 and FP-D06 remain protected from reimplementation.
Reviewed source snapshot: 69a9640eea9a16f5e65344df56a04f233f4808f1.

## Existing tests already present

RemoteEndpointPolicyTest currently covers:
- HTTPS-only syntax, embedded credentials, query/fragment rejection.
- Localhost/internal host and reserved local zone apex/subdomain rejection.
- Loopback, link-local, private and mixed public/private DNS answer rejection.
- Empty DNS response rejection.
- Additional IPv4 special-purpose ranges and IPv6 ULA, IETF special-purpose, documentation and 6to4 transition ranges.
- Metadata aliases: metadata, metadata.goog and instance-data.
- Localhost suffix and trailing-dot variants.
- Exact local Ollama URL/loopback constraints.

GitHubRepoClonerPolicyTest currently covers:
- Safe branch names, traversal and URL injection branch-name rejection.
- Full ZIP entry path validation before wrapper-folder stripping.
- Exact compression-ratio boundary and archive entry/path complexity budgets.
- Clone backup restoration into a vacant target.
- Private DNS answers and HTTPS-to-HTTP redirect downgrade policy.

## Remaining targeted gaps

- DNS rebinding regression: one hostname returns a public address on the first lookup and a private/link-local address on a later lookup; guarded DNS must reject the later answer.
- IPv4-mapped IPv6 literals that encode loopback/private addresses.
- Explicit NAT64/translation range cases in addition to the existing 6to4 and IETF special-purpose coverage.
- A real redirect-chain test proving every redirect hop is revalidated, not only client configuration and direct DNS wrapper behavior. The GitHub client currently enables redirects but disables SSL downgrade; its DNS wrapper must be exercised for every new host.
- Metadata numeric IP and alternative alias cases if not already rejected by the generic address policy.

## Next action

Add only focused regression tests for DNS rebinding, IPv4-mapped IPv6 and translation ranges after the currently running Android workflow finishes. Do not change RemoteEndpointPolicy or GitHub archive logic unless a test fails. For redirect-chain integration, use an existing HTTP test seam if present; otherwise keep it OPEN rather than introducing a broad client refactor. Record exact SHA, run ID, test count and result.
