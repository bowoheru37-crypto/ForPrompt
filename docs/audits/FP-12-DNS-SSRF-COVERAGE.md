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


## 2027-01-01 regression tests added — CI pending

Two JVM tests were added to `RemoteEndpointPolicyTest.kt` in test commit `077f81a86b9586279da403e17d8696c2908dadce`:

- `rejectsDnsRebindingWhenASecondLookupReturnsPrivateAddress` uses a deterministic DNS stub that returns a public address on the first call and a private address on the second. It asserts that each lookup is revalidated and the second result is rejected.
- `rejectsIpv4MappedIpv6LoopbackAddress` constructs an IPv4-mapped IPv6 loopback address and asserts guarded DNS rejects it.

No production policy code changed. Android CI run `53011767388` is running on the exact test commit. These two tests are NOT yet verified; inspect JUnit and full CI before changing status. Remaining gaps include explicit NAT64/translation-range cases and redirect-chain integration proving each hop is revalidated.


## Unit-test verification — 2027-01-01

- Android CI run `53011767388`, exact test commit `077f81a86b9586279da403e17d8696c2908dadce`, unit/Robolectric report artifact `18347944839` inspected.
- Aggregate JUnit: 26 suites, 167 tests, 0 failures, 0 errors, 0 skipped.
- Both added testcases are present and pass: `rejectsDnsRebindingWhenASecondLookupReturnsPrivateAddress` and `rejectsIpv4MappedIpv6LoopbackAddress`.
- API24/API25 instrumented jobs and the remaining Android/API35/Maestro steps are still in progress; exact full-run acceptance is not yet complete. FP-12 remains IN-PROGRESS. NAT64/translation-range and redirect-chain integration gaps remain.


## Superseding platform-validation correction — 2027-01-01

- Android CI run `53011767388` completed SUCCESS on test SHA `077f81a86b9586279da403e17d8696c2908dadce`.
- API24 retry job `164187888326` completed SUCCESS. Artifact `18355121257` was downloaded and its JUnit XML inspected: 10 tests, 0 failures, 0 errors, 0 skipped.
- API25, API35, unit/Robolectric, Maestro, lint/build, Firestore emulator, Gitleaks, Kotlin/XML SAST, dependency-lock validation and OSV also passed in the same run. The two FP-12 unit regressions remain verified (unit report `18347944839`, 167/167).
- The earlier in-progress API24/full-run notes above are historical and superseded. FP-12 remains IN-PROGRESS only for explicit NAT64/translation-range regression cases and redirect-chain integration proving that every redirect hop is rejected or revalidated. No production endpoint policy change was made in this test batch.

## Local workspace Pass 30 test update — 2027-01-02 (`main` codebase)

- Added 3 JVM tests in `app/src/test/java/com/example/SecurityAndSyncUnitTest.kt` (no production `EndpointPolicy` changes required):
  1. `endpointPolicy_blocksNat64LocalUseTranslatedDiscardAndSiteLocalIpv6` (`64:ff9b:1::/48`, `::ffff:0:0:0/96`, `100::/64`, `fec0::/10`).
  2. `guardedHttpClient_networkInterceptorBlocksUnsafeRedirectBeforeConnect` (exercises the actual `EndpointPolicy.createGuardedHttpClient` network interceptor against a 302 redirect to `https://169.254.169.254/latest/meta-data/`, asserting `SecurityException` and closed response body).
  3. `awaitResponse_cancelsCallOnCoroutineCancellationAndClosesLateResponse` (proves `OkHttpCallExtensions.awaitResponse()` cancels the underlying `Call` immediately on coroutine cancellation and closes any late arriving `Response`).
- Local suite result: **20 suites, 138/138 tests, 0 fail/err/skip**. Still pending: push to GitHub for hosted CI confirmation on the updated SHA (and optional full multi-hop `MockWebServer` socket test if added later).

