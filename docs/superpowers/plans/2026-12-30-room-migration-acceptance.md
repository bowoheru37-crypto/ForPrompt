# Room Migration Acceptance Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Prove that Room v1/v2 databases created with the historical single-column primary key migrate without data loss to the current v3 owner-scoped composite primary key.

**Architecture:** Keep production migrations and DAO contracts unchanged unless a test demonstrates a defect. Replace inaccurate test-only fixtures with legacy entities whose schema exactly matches the historical v1/v2 model, then exercise migration through the real Room open path.

**Tech Stack:** Kotlin, Room 2.7.0, SQLite, Robolectric, JUnit 4, Gradle 9.3.1.

**Spec:** Issue #1 acceptance matrix, P0 data integrity; historical source snapshot at `42ecbfecc7ce57ff82b808a260b20c3b34b42522`.

## Global Constraints

- Work only on `integration/forprompt-comprehensive-audit`; keep `main` unchanged.
- Preserve the Room v3 schema, explicit migration chain and owner-scoped DAO APIs.
- Do not use destructive migration fallback.
- Keep project data and history; no production files are deleted.
- Every claimed test pass must be tied to an exact commit SHA and workflow run.
- Do not claim physical-device acceptance from Robolectric or emulator results.

## Review Focus

- A v1 fixture must use the historical single-column `id` primary key, not current v3 entity classes.
- A v1 → v3 migration must preserve values for all five cached entity tables and create the pending-deletion table.
- A v2 → v3 migration must retain existing deletion intents and preserve every cached family.
- Duplicate IDs owned by different users must coexist after v3 migration.
- Migration failures must not be hidden by destructive fallback.

---

### Task 1: Replace inaccurate v1 migration fixture with historical schema

**Files:**
- Modify: `app/src/test/java/com/example/data/local/ForgeDatabaseSyncTest.kt`
- Production source remains unchanged unless the corrected test exposes a real migration defect.

**Interfaces:**
- Consumes: `ForgeDatabase.MIGRATION_1_2`, `ForgeDatabase.MIGRATION_2_3`.
- Produces: legacy v1 Room entities/DAOs in test source with one-column `id` primary keys, suitable for constructing actual v1 files.

- [ ] **Step 1: Write the failing fixture assertion** named `versionOneFixtureUsesHistoricalSingleColumnPrimaryKey`. Query `PRAGMA table_info('cached_projects')` on a file-backed v1 fixture and assert `id` is the only column with `pk > 0`.
- [ ] **Step 2: Run the named test** with `./gradlew --no-daemon :app:testDebugUnitTest --tests com.example.data.local.ForgeDatabaseSyncTest.versionOneFixtureUsesHistoricalSingleColumnPrimaryKey`. Expected before correction: FAIL because the current fixture imports the v3 `CachedProjectEntity` whose primary key is `(userId, id)`.
- [ ] **Step 3: Implement legacy test fixtures** using v1 entity data classes with the historical field names/types and `@PrimaryKey val id: String`; wire `ForgeDatabaseV1` to those classes. Do not change production entities.
- [ ] **Step 4: Run the named test again.** Expected: PASS and `PRAGMA table_info` reports `id` as the sole primary-key column.
- [ ] **Step 5: Run the full unit/Robolectric suite** with `./gradlew --no-daemon :app:testDebugUnitTest`. Expected: BUILD SUCCESSFUL and zero failed tests.
- [ ] **Step 6: Commit** as `test(storage): use historical Room v1 migration schema`.

### Task 2: Verify all cached entity families through v1 → v3

**Files:**
- Modify: `app/src/test/java/com/example/data/local/ForgeDatabaseSyncTest.kt`.

**Interfaces:**
- Consumes: historical v1 fixtures from Task 1 and production v3 DAOs.
- Produces: an integration-level migration assertion covering projects, messages, brain items, connectors, deploy records and pending deletions.

- [ ] **Step 1: Add** `versionOneDatabaseMigratesAllCachedFamiliesWithoutDataLoss`. Populate one row in each legacy table with distinct known values; open it as v3 with both migrations; assert all fields and ownership values survive and that pending_deletions exists.
- [ ] **Step 2: Run only the new test.** Expected: PASS if the production migration preserves each original table shape; otherwise capture the precise SQLite/Room validation or data mismatch.
- [ ] **Step 3: If the test fails, investigate the exact migration/column mapping before changing production code. Add the smallest failing assertion or test reproducer first, then repair the root cause.
- [ ] **Step 4: Run the full unit/Robolectric suite.** Expected: BUILD SUCCESSFUL and zero failed tests.
- [ ] **Step 5: Commit** as `test(storage): cover all Room v1 migration tables`.

### Task 3: Verify v2 → v3 migration and tombstone preservation

**Files:**
- Modify: `app/src/test/java/com/example/data/local/ForgeDatabaseSyncTest.kt`.

**Interfaces:**
- Consumes: v1 legacy table definitions plus the v2 `pending_deletions` table from `MIGRATION_1_2`.
- Produces: a v2 file-backed fixture and an exact v2 → v3 migration test.

- [ ] **Step 1: Add** `versionTwoDatabaseMigratesAndPreservesPendingDeletionTombstones`. Construct v2 with legacy single-column cache keys and an existing pending deletion row; migrate using only `MIGRATION_2_3`; assert the row remains and all user-scoped cached rows survive.
- [ ] **Step 2: Run only the new test.** Expected: PASS; no deletion intent may be lost.
- [ ] **Step 3: Run the full unit/Robolectric suite.** Expected: BUILD SUCCESSFUL and zero failed tests.
- [ ] **Step 4: Commit** as `test(storage): cover Room v2 tombstone migration`.

## Closing verification

- [ ] Re-read current Room entities and both migration implementations against the historical v1 schema and tests.
- [ ] Verify there is no `fallbackToDestructiveMigration` call.
- [ ] Run exact-head Android CI and confirm the Android and Firestore jobs both pass.
- [ ] Record tested commit SHA, CI run ID, test names, counts and any remaining limitations in Issue #1 and the Stage 3 audit ledger.
- [ ] Do not close Issue #1 until the remaining independent security, Firebase, device and supply-chain criteria are complete or explicitly risk-accepted.
