# FP-10 — archive/import/export adversarial coverage map

Status: OPEN. This is a coverage audit, not a claim that the full matrix passed.
Reviewed branch: integration/forprompt-comprehensive-audit.
Reviewed source snapshot: 69a9640eea9a16f5e65344df56a04f233f4808f1.

## Existing verified test coverage

| Existing test | Coverage already present |
|---|---|
| BoundedInputReaderTest.readsExactlyWithinLimit | Exact byte-budget success |
| BoundedInputReaderTest.rejectsFirstByteBeyondLimitWithoutReturningOversizedBuffer | One-byte lookahead rejects oversize |
| BoundedInputReaderTest.recoversFromZeroLengthBulkRead | Zero-read fallback |
| BoundedInputReaderTest.streamingCopyMakesProgressWhenBulkReadReturnsZero | Streaming zero-read progress |
| BoundedInputReaderTest.streamingCopyRejectsDataBeyondConfiguredBudget | Streaming byte cap |
| BoundedInputReaderTest.prefixReadStopsAtLimitWithoutConsumingMoreInput | Bounded prefix behavior |
| BoundedInputReaderTest.checksCoroutineCancellationBeforeReading | Cancellation before read |
| WorkspaceBundleIoTest (7 tests) | Versioned JSON parsing, unsupported format, project-count cap, raw input byte cap and export size cap |
| GitHubRepoClonerPolicyTest (10 tests) | Branch/slug validation, ZIP path traversal, compression-ratio boundary, entry/path budgets, clone restore into vacant target, cancellation and DNS/TLS policy |

The code also declares 25 MiB download, 35 MiB extracted-data, 450-file, 1,500-entry and 6,000-path-segment limits, and checks free disk space during download/extraction. These are code controls, not proof that disk-full and rollback paths work.

## Missing acceptance evidence

- Real ZIP fixtures covering an empty archive, a single huge entry and a multi-entry ZIP bomb.
- Disk-full or write-failure injection during download and extraction.
- Cancellation/interruption after partial extraction with proof that the old clone remains intact and staging/temp files are cleaned.
- Failed promotion plus successful rollback, and rollback failure preserving the backup directory.
- Concurrent clone/import/export operations and their serialization/cleanup behavior.
- End-to-end test that validates actual ZIP entry accounting, decompression limits and archive root wrapper normalization together.

## Next action

Add only narrow regression tests where a seam already exists. For disk-full, interrupted extraction and promotion rollback, first introduce a small injectable filesystem/stream seam only if a failing reproducer demonstrates a defect; do not refactor the whole cloner. Keep FP-10 OPEN until each required case has an exact test name, run ID, exact SHA and result.

## Local workspace Pass 30 defect fix & test update — 2027-01-02

- **Defect caught & fixed (`app/src/main/java/com/example/data/github/GitHubRepoCloner.kt`)**: `extractArchiveSafely()` previously ran `stripTopFolder` before checking `..`/`.` segments, allowing `"../outside.txt"` to be stripped into `outside.txt` inside `stagingDir`. Moved the segment filter ahead of `stripTopFolder`.
- **New passing Robolectric regression (`ArchiveAndVaultRobolectricTest.archiveExtraction_handlesEmptyDuplicatePreStripTraversalAndCancellation`)**: verifies real empty ZIP `(0, 0L)`, byte-patched real duplicate-entry ZIP (`v2` overwrites `v1` deterministically), pre-strip (`../outside.txt`) and post-strip (`repo-main/sub/../../escape.txt`) traversal absence inside both parent and staging dirs, multi-entry cumulative compression-ratio bomb blocking, and cooperative `CancellationException`.
- Local suite result: **20 suites, 138/138 tests, 0 fail/err/skip**. Still pending for full FP-10 closure: real filesystem disk-full injection (`ENOSPC`) and rollback-failure directory preservation tests on exact pushed GitHub SHA.

