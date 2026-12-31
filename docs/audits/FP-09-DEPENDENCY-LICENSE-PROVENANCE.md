# FP-09 — dependency license and provenance inventory (partial)

Status: OPEN. Lock reproducibility and vulnerability scanning are not a substitute for license review.
Reviewed lock snapshot: source SHA 69a9640eea9a16f5e65344df56a04f233f4808f1.
Security evidence: run 52949932516 SUCCESS; run 52952842262 SUCCESS on the subsequent Maestro-only test source SHA.

## npm lockfile inventory

package-lock.json contains 646 versioned package entries. 645 contain a license field; one is missing:

- fuzzy@0.1.3 — npm registry tarball https://registry.npmjs.org/fuzzy/-/fuzzy-0.1.3.tgz — no license field in the committed lock entry. Obtain authoritative package metadata/license text and record before release.

License field counts (package entries, not legal opinions):

| License expression | Packages |
|---|---:|
| MIT | 443 |
| Apache-2.0 | 121 |
| ISC | 41 |
| BSD-3-Clause | 21 |
| BlueOak-1.0.0 | 8 |
| BSD-2-Clause | 4 |
| Python-2.0 | 1 |
| public domain | 1 |
| CC0-1.0 | 1 |
| 0BSD | 1 |
| BSD | 1 |
| (BSD-2-Clause OR MIT OR Apache-2.0) | 1 |
| (MIT OR CC0-1.0) | 1 |
| Missing | 1 |
| **Total** | **646** |

The npm lock entries include resolved registry URLs and integrity hashes, providing package source/integrity provenance. License expressions still require policy review; this count is not a compatibility approval.

## Gradle lockfile inventory

app/gradle.lockfile contains 547 versioned module coordinates across application, unit-test, Android-test, lint and KSP configurations. Gradle lock entries pin module/version/configuration but do not embed license metadata or per-artifact source URLs. A generated dependency report plus authoritative POM/module metadata is still required to record the license and source for all 547 coordinates. Do not infer a license from the group name or assume all AndroidX/Firebase transitive artifacts share one license.

## Security/reproducibility evidence

- Security run 52949932516 on SHA 69a9640: Gitleaks, MobSFScan, npm/Gradle lock reproducibility and OSV succeeded.
- Security run 52952842262 on a later Maestro-only test SHA: Security workflow SUCCESS.
- OSV log: No issues found.
- These runs validate lock integrity and known vulnerabilities at scan time; they do not certify license compliance.

## Required completion

1. Resolve authoritative license and source for fuzzy@0.1.3.
2. Export all 547 Gradle coordinates with resolved artifact repository URL, POM/module license expression and source project.
3. Check license texts/notices, dual-license choices, copyleft obligations, attribution and distribution restrictions.
4. Record direct-vs-transitive relationship, version, source, license and approval for every dependency.
5. Re-run lock reproducibility and OSV after any dependency change.

No dependency was added or upgraded. Keep FP-09 OPEN until every npm and Gradle dependency has complete, reviewed license and provenance evidence.
