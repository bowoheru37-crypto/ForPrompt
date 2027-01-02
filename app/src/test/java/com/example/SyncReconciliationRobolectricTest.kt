package com.example

import android.content.Context
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import com.example.data.CachedProjectEntity
import com.example.data.local.ForgeDatabase
import com.example.data.repository.SnapshotReconciler
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class SyncReconciliationRobolectricTest {

    private lateinit var db: ForgeDatabase

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, ForgeDatabase::class.java)
            .allowMainThreadQueries()
            .build()
    }

    @After
    fun tearDown() {
        db.close()
    }

    private fun project(id: String, title: String, synced: Boolean, uid: String = "u1") =
        CachedProjectEntity(
            id = id,
            userId = uid,
            title = title,
            kind = "WEB_APP",
            prompt = "p",
            code = "<html></html>",
            language = "html",
            aspectRatio = "",
            resolution = "",
            modelName = com.example.data.AiModelCatalog.GEMINI_HYDROGEN,
            tagsCsv = "",
            starred = false,
            updatedAtMs = 1_000L,
            synced = synced
        )

    @Test
    fun offlineDeleteTombstonePreventsResurrectionOnStaleSnapshot() = runTest {
        val uid = "u1"
        db.projectDao().upsertAll(
            listOf(
                project("p_keep", "Keep", synced = true),
                project("p_del", "Deleted Offline", synced = true),
                project("p_local_edit", "Local Draft", synced = false),
                project("p_remote_gone", "Deleted Remotely", synced = true)
            )
        )

        // Queue tombstone and remove local row (simulating offline delete failure leaving tombstone intact)
        SnapshotReconciler.queueDeleteAndRemoveLocal(
            db = db,
            userId = uid,
            collectionName = "projects",
            docIds = listOf("p_del"),
            queueTombstones = true,
            deleteLocal = { db.projectDao().deleteById(uid, it) }
        )

        assertEquals(1, db.pendingDeleteDao().countForUser(uid))
        assertEquals(listOf("p_del"), db.pendingDeleteDao().getIds(uid, "projects"))

        // Stale remote snapshot still includes p_del and old version of p_local_edit, omits p_remote_gone
        val staleSnapshot = listOf(
            project("p_keep", "Keep Updated", synced = true),
            project("p_del", "Ghost From Cloud", synced = true),
            project("p_local_edit", "Stale Cloud Copy", synced = true)
        )

        SnapshotReconciler.reconcileCollection(
            db = db,
            userId = uid,
            collectionName = "projects",
            incoming = staleSnapshot,
            idOf = { it.id },
            getUnsyncedIds = { db.projectDao().getUnsyncedIds(uid).toSet() },
            getSyncedIds = { db.projectDao().getSyncedIds(uid).toSet() },
            upsertAll = { db.projectDao().upsertAll(it) },
            deleteById = { db.projectDao().deleteById(uid, it) }
        )

        val rows = db.projectDao().observeAll(uid).first().associateBy { it.id }
        assertEquals("Keep Updated", rows["p_keep"]?.title)
        assertFalse("Tombstoned project must not resurrect", rows.containsKey("p_del"))
        assertFalse("Remotely deleted synced project must be pruned", rows.containsKey("p_remote_gone"))
        assertEquals("Local Draft", rows["p_local_edit"]?.title)
        assertFalse("Unsynced row must remain unsynced", rows["p_local_edit"]?.synced ?: true)
        assertEquals(1, db.pendingDeleteDao().countForUser(uid))
    }

    @Test
    fun emptySnapshotClearsOnlySyncedRowsAndPreservesUnsynced() = runTest {
        val uid = "u1"
        db.projectDao().upsertAll(
            listOf(
                project("p_synced", "Synced", synced = true),
                project("p_unsynced", "Offline New", synced = false)
            )
        )

        SnapshotReconciler.reconcileCollection(
            db = db,
            userId = uid,
            collectionName = "projects",
            incoming = emptyList<CachedProjectEntity>(),
            idOf = { it.id },
            getUnsyncedIds = { db.projectDao().getUnsyncedIds(uid).toSet() },
            getSyncedIds = { db.projectDao().getSyncedIds(uid).toSet() },
            upsertAll = { db.projectDao().upsertAll(it) },
            deleteById = { db.projectDao().deleteById(uid, it) }
        )

        val rows = db.projectDao().observeAll(uid).first().associateBy { it.id }
        assertFalse(rows.containsKey("p_synced"))
        assertTrue(rows.containsKey("p_unsynced"))
    }

    @Test
    fun migration1To2_createsPendingDeletesTableWithoutDataLoss() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val dbName = "migration_test_1_2.db"
        context.deleteDatabase(dbName)

        val helper = FrameworkSQLiteOpenHelperFactory().create(
            SupportSQLiteOpenHelper.Configuration.builder(context)
                .name(dbName)
                .callback(object : SupportSQLiteOpenHelper.Callback(1) {
                    override fun onCreate(db: SupportSQLiteDatabase) {
                        db.execSQL(
                            """
                            CREATE TABLE `cached_projects` (
                                `id` TEXT NOT NULL, `userId` TEXT NOT NULL, `title` TEXT NOT NULL,
                                `kind` TEXT NOT NULL, `prompt` TEXT NOT NULL, `code` TEXT NOT NULL,
                                `language` TEXT NOT NULL, `aspectRatio` TEXT NOT NULL, `resolution` TEXT NOT NULL,
                                `modelName` TEXT NOT NULL, `tagsCsv` TEXT NOT NULL, `starred` INTEGER NOT NULL,
                                `updatedAtMs` INTEGER NOT NULL, `synced` INTEGER NOT NULL,
                                PRIMARY KEY(`id`)
                            )
                            """.trimIndent()
                        )
                        db.execSQL(
                            """
                            INSERT INTO cached_projects VALUES (
                                'legacy1','u1','Legacy App','WEB_APP','p','<html/>','html','','','gemini','','0',1234,1
                            )
                            """.trimIndent()
                        )
                    }
                    override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
                })
                .build()
        )
        try {
            val writable = helper.writableDatabase
            ForgeDatabase.MIGRATION_1_2.migrate(writable)

            writable.query("SELECT id, title FROM cached_projects").use { c ->
                assertTrue(c.moveToFirst())
                assertEquals("legacy1", c.getString(0))
                assertEquals("Legacy App", c.getString(1))
            }
            writable.execSQL(
                "INSERT INTO pending_deletes (userId, collectionName, docId, queuedAtMs) VALUES ('u1', 'projects', 'p9', 5000)"
            )
            writable.query("SELECT COUNT(*) FROM pending_deletes").use { c ->
                assertTrue(c.moveToFirst())
                assertEquals(1, c.getInt(0))
            }
        } finally {
            helper.close()
            context.deleteDatabase(dbName)
        }
    }

    @Test
    fun ownerScopedCompositeKeysIsolateUsersWithSameDocId() = runTest {
        db.projectDao().upsert(project("shared_id", "Alice App", synced = true, uid = "alice"))
        db.projectDao().upsert(project("shared_id", "Bob App", synced = true, uid = "bob"))

        db.projectDao().deleteById("alice", "shared_id")

        val aliceRows = db.projectDao().observeAll("alice").first()
        val bobRows = db.projectDao().observeAll("bob").first()
        assertTrue(aliceRows.isEmpty())
        assertEquals(1, bobRows.size)
        assertEquals("Bob App", bobRows.first().title)
    }

    @Test
    fun migration2To3_preservesRowsAndAllowsDuplicateDocIdsAcrossUsers() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val dbName = "migration_test_2_3.db"
        context.deleteDatabase(dbName)

        val helper = FrameworkSQLiteOpenHelperFactory().create(
            SupportSQLiteOpenHelper.Configuration.builder(context)
                .name(dbName)
                .callback(object : SupportSQLiteOpenHelper.Callback(2) {
                    override fun onCreate(db: SupportSQLiteDatabase) {
                        db.execSQL("CREATE TABLE `cached_projects` (`id` TEXT NOT NULL, `userId` TEXT NOT NULL, `title` TEXT NOT NULL, `kind` TEXT NOT NULL, `prompt` TEXT NOT NULL, `code` TEXT NOT NULL, `language` TEXT NOT NULL, `aspectRatio` TEXT NOT NULL, `resolution` TEXT NOT NULL, `modelName` TEXT NOT NULL, `tagsCsv` TEXT NOT NULL, `starred` INTEGER NOT NULL, `updatedAtMs` INTEGER NOT NULL, `synced` INTEGER NOT NULL, PRIMARY KEY(`id`))")
                        db.execSQL("CREATE TABLE `cached_messages` (`id` TEXT NOT NULL, `userId` TEXT NOT NULL, `sessionId` TEXT NOT NULL, `role` TEXT NOT NULL, `text` TEXT NOT NULL, `modelName` TEXT NOT NULL, `attachmentLabel` TEXT NOT NULL, `createdAtMs` INTEGER NOT NULL, `synced` INTEGER NOT NULL, PRIMARY KEY(`id`))")
                        db.execSQL("CREATE TABLE `cached_brain_items` (`id` TEXT NOT NULL, `userId` TEXT NOT NULL, `category` TEXT NOT NULL, `title` TEXT NOT NULL, `content` TEXT NOT NULL, `enabled` INTEGER NOT NULL, `tagsCsv` TEXT NOT NULL, `updatedAtMs` INTEGER NOT NULL, `synced` INTEGER NOT NULL, PRIMARY KEY(`id`))")
                        db.execSQL("CREATE TABLE `cached_connectors` (`id` TEXT NOT NULL, `userId` TEXT NOT NULL, `kind` TEXT NOT NULL, `name` TEXT NOT NULL, `endpointOrRepo` TEXT NOT NULL, `modelId` TEXT NOT NULL, `description` TEXT NOT NULL, `enabled` INTEGER NOT NULL, `hasKey` INTEGER NOT NULL, `updatedAtMs` INTEGER NOT NULL, `synced` INTEGER NOT NULL, PRIMARY KEY(`id`))")
                        db.execSQL("CREATE TABLE `cached_deploy_records` (`id` TEXT NOT NULL, `userId` TEXT NOT NULL, `projectTitle` TEXT NOT NULL, `target` TEXT NOT NULL, `configText` TEXT NOT NULL, `status` TEXT NOT NULL, `updatedAtMs` INTEGER NOT NULL, `synced` INTEGER NOT NULL, PRIMARY KEY(`id`))")
                        db.execSQL("INSERT INTO cached_projects VALUES ('dup','u1','U1 App','WEB_APP','p','<html/>','html','','','gemini','','0',1234,1)")
                    }
                    override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
                })
                .build()
        )
        try {
            val writable = helper.writableDatabase
            ForgeDatabase.MIGRATION_2_3.migrate(writable)
            // Now inserting the same docId for another owner succeeds without overwriting u1
            writable.execSQL("INSERT INTO cached_projects VALUES ('dup','u2','U2 App','WEB_APP','p','<html/>','html','','','gemini','','0',1235,1)")
            writable.query("SELECT COUNT(*) FROM cached_projects WHERE id = 'dup'").use { c ->
                assertTrue(c.moveToFirst())
                assertEquals(2, c.getInt(0))
            }
        } finally {
            helper.close()
            context.deleteDatabase(dbName)
        }
    }

    @Test
    fun compareAndMarkSynced_protectsConcurrentEditsAndDeletesAcrossAllFiveEntities() = runTest {
        val uid = "u1"

        // 1. Project: stale snapshot rejected after concurrent edit; deleted row never resurrected; matching snapshot marked synced
        val p1 = project("p1", "V1", synced = false, uid = uid)
        db.projectDao().upsert(p1)
        db.projectDao().upsert(p1.copy(title = "V2", updatedAtMs = 2_000L))
        assertFalse(db.projectDao().markSyncedIfMatches(p1))
        assertEquals("V2", db.projectDao().getById(uid, "p1")?.title)
        assertFalse(db.projectDao().getById(uid, "p1")?.synced ?: true)
        assertTrue(db.projectDao().markSyncedIfMatches(p1.copy(title = "V2", updatedAtMs = 2_000L)))
        assertTrue(db.projectDao().getById(uid, "p1")?.synced ?: false)
        db.projectDao().deleteById(uid, "p1")
        assertFalse(db.projectDao().markSyncedIfMatches(p1.copy(title = "V2", updatedAtMs = 2_000L)))
        assertEquals(null, db.projectDao().getById(uid, "p1"))

        // 2. Message
        val m1 = com.example.data.CachedMessageEntity("m1", uid, "s1", "user", "hi", "m", "", 100L, synced = false)
        db.messageDao().upsert(m1)
        db.messageDao().upsert(m1.copy(text = "edited"))
        assertFalse(db.messageDao().markSyncedIfMatches(m1))
        assertTrue(db.messageDao().markSyncedIfMatches(m1.copy(text = "edited")))

        // 3. BrainItem
        val b1 = com.example.data.CachedBrainItemEntity("b1", uid, "MEMORY", "T1", "C1", true, "", 100L, synced = false)
        db.brainDao().upsert(b1)
        db.brainDao().upsert(b1.copy(enabled = false))
        assertFalse(db.brainDao().markSyncedIfMatches(b1))
        assertTrue(db.brainDao().markSyncedIfMatches(b1.copy(enabled = false)))

        // 4. Connector
        val c1 = com.example.data.CachedConnectorEntity("c1", uid, "PLUGIN", "P", "https://example.com", "", "", true, false, 100L, synced = false)
        db.connectorDao().upsert(c1)
        db.connectorDao().upsert(c1.copy(enabled = false))
        assertFalse(db.connectorDao().markSyncedIfMatches(c1))
        assertTrue(db.connectorDao().markSyncedIfMatches(c1.copy(enabled = false)))

        // 5. DeployRecord
        val d1 = com.example.data.CachedDeployRecordEntity("d1", uid, "App", "DOCKER", "FROM", "READY", 100L, synced = false)
        db.deployRecordDao().upsert(d1)
        db.deployRecordDao().upsert(d1.copy(status = "EXPORTED"))
        assertFalse(db.deployRecordDao().markSyncedIfMatches(d1))
        assertTrue(db.deployRecordDao().markSyncedIfMatches(d1.copy(status = "EXPORTED")))
    }

    @Test
    fun allFiveFamilies_reconcileTombstonesConflictsAndIsolateTwoAccounts() = runTest {
        val alice = "alice_uid"
        val bob = "bob_uid"

        // Seed alice + bob with identical doc IDs across all 5 entity families
        db.projectDao().upsertAll(listOf(
            project("id1", "Alice Edit", synced = false, uid = alice),
            project("id_del", "Alice Del", synced = true, uid = alice),
            project("id1", "Bob Project", synced = true, uid = bob)
        ))
        db.messageDao().upsertAll(listOf(
            com.example.data.CachedMessageEntity("id1", alice, "s1", "user", "Alice Msg", "m", "", 1L, synced = false),
            com.example.data.CachedMessageEntity("id_gone", alice, "s1", "user", "Gone", "m", "", 1L, synced = true),
            com.example.data.CachedMessageEntity("id1", bob, "s1", "user", "Bob Msg", "m", "", 1L, synced = true)
        ))
        db.brainDao().upsertAll(listOf(
            com.example.data.CachedBrainItemEntity("id1", alice, "MEMORY", "Alice Brain", "C", true, "", 1L, synced = false),
            com.example.data.CachedBrainItemEntity("id_del", alice, "KNOWLEDGE", "Del", "C", true, "", 1L, synced = true),
            com.example.data.CachedBrainItemEntity("id1", bob, "MEMORY", "Bob Brain", "C", true, "", 1L, synced = true)
        ))
        db.connectorDao().upsertAll(listOf(
            com.example.data.CachedConnectorEntity("id1", alice, "PLUGIN", "Alice Conn", "https://a.example", "", "", true, false, 1L, synced = false),
            com.example.data.CachedConnectorEntity("id_gone", alice, "PLUGIN", "Gone", "https://g.example", "", "", true, false, 1L, synced = true),
            com.example.data.CachedConnectorEntity("id1", bob, "PLUGIN", "Bob Conn", "https://b.example", "", "", true, false, 1L, synced = true)
        ))
        db.deployRecordDao().upsertAll(listOf(
            com.example.data.CachedDeployRecordEntity("id1", alice, "Alice Deploy", "DOCKER", "FROM", "READY", 1L, synced = false),
            com.example.data.CachedDeployRecordEntity("id_del", alice, "Del Deploy", "DOCKER", "FROM", "READY", 1L, synced = true),
            com.example.data.CachedDeployRecordEntity("id1", bob, "Bob Deploy", "DOCKER", "FROM", "READY", 1L, synced = true)
        ))

        // Queue tombstones for alice only
        SnapshotReconciler.queueDeleteAndRemoveLocal(db, alice, "projects", listOf("id_del"), true) { db.projectDao().deleteById(alice, it) }
        SnapshotReconciler.queueDeleteAndRemoveLocal(db, alice, "brainItems", listOf("id_del"), true) { db.brainDao().deleteById(alice, it) }
        SnapshotReconciler.queueDeleteAndRemoveLocal(db, alice, "deployRecords", listOf("id_del"), true) { db.deployRecordDao().deleteById(alice, it) }

        // Reconcile stale remote snapshots for alice
        SnapshotReconciler.reconcileCollection(
            db, alice, "projects",
            listOf(project("id1", "Stale", true, alice), project("id_del", "Ghost", true, alice)),
            { it.id },
            { db.projectDao().getUnsyncedIds(alice).toSet() },
            { db.projectDao().getSyncedIds(alice).toSet() },
            { db.projectDao().upsertAll(it) },
            { db.projectDao().deleteById(alice, it) }
        )
        SnapshotReconciler.reconcileCollection(
            db, alice, "messages",
            listOf(com.example.data.CachedMessageEntity("id1", alice, "s1", "user", "Stale", "m", "", 1L, true)),
            { it.id },
            { db.messageDao().getUnsyncedIds(alice).toSet() },
            { db.messageDao().getSyncedIds(alice).toSet() },
            { db.messageDao().upsertAll(it) },
            { db.messageDao().deleteById(alice, it) }
        )
        SnapshotReconciler.reconcileCollection(
            db, alice, "brainItems",
            listOf(
                com.example.data.CachedBrainItemEntity("id1", alice, "MEMORY", "Stale", "C", true, "", 1L, true),
                com.example.data.CachedBrainItemEntity("id_del", alice, "KNOWLEDGE", "Ghost", "C", true, "", 1L, true)
            ),
            { it.id },
            { db.brainDao().getUnsyncedIds(alice).toSet() },
            { db.brainDao().getSyncedIds(alice).toSet() },
            { db.brainDao().upsertAll(it) },
            { db.brainDao().deleteById(alice, it) }
        )
        SnapshotReconciler.reconcileCollection(
            db, alice, "connectors",
            listOf(com.example.data.CachedConnectorEntity("id1", alice, "PLUGIN", "Stale", "https://a.example", "", "", true, false, 1L, true)),
            { it.id },
            { db.connectorDao().getUnsyncedIds(alice).toSet() },
            { db.connectorDao().getSyncedIds(alice).toSet() },
            { db.connectorDao().upsertAll(it) },
            { db.connectorDao().deleteById(alice, it) }
        )
        SnapshotReconciler.reconcileCollection(
            db, alice, "deployRecords",
            listOf(
                com.example.data.CachedDeployRecordEntity("id1", alice, "Stale", "DOCKER", "FROM", "READY", 1L, true),
                com.example.data.CachedDeployRecordEntity("id_del", alice, "Ghost", "DOCKER", "FROM", "READY", 1L, true)
            ),
            { it.id },
            { db.deployRecordDao().getUnsyncedIds(alice).toSet() },
            { db.deployRecordDao().getSyncedIds(alice).toSet() },
            { db.deployRecordDao().upsertAll(it) },
            { db.deployRecordDao().deleteById(alice, it) }
        )

        // Verify alice: unsynced edits preserved, tombstones not resurrected, remote deletes pruned
        assertEquals("Alice Edit", db.projectDao().getById(alice, "id1")?.title)
        assertEquals(null, db.projectDao().getById(alice, "id_del"))
        assertEquals("Alice Msg", db.messageDao().getById(alice, "id1")?.text)
        assertEquals(null, db.messageDao().getById(alice, "id_gone"))
        assertEquals("Alice Brain", db.brainDao().getById(alice, "id1")?.title)
        assertEquals(null, db.brainDao().getById(alice, "id_del"))
        assertEquals("Alice Conn", db.connectorDao().getById(alice, "id1")?.name)
        assertEquals(null, db.connectorDao().getById(alice, "id_gone"))
        assertEquals("Alice Deploy", db.deployRecordDao().getById(alice, "id1")?.projectTitle)
        assertEquals(null, db.deployRecordDao().getById(alice, "id_del"))

        // Verify bob: 100% untouched across all 5 families
        assertEquals("Bob Project", db.projectDao().getById(bob, "id1")?.title)
        assertEquals("Bob Msg", db.messageDao().getById(bob, "id1")?.text)
        assertEquals("Bob Brain", db.brainDao().getById(bob, "id1")?.title)
        assertEquals("Bob Conn", db.connectorDao().getById(bob, "id1")?.name)
        assertEquals("Bob Deploy", db.deployRecordDao().getById(bob, "id1")?.projectTitle)
        assertEquals(0, db.pendingDeleteDao().countForUser(bob))
        assertEquals(3, db.pendingDeleteDao().countForUser(alice))
    }

    @Test
    fun fullChainedMigration1To3_passesRoomSchemaValidationAndNullSafeguards() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val dbName = "chained_migration_1_3.db"
        context.deleteDatabase(dbName)

        // Create a raw v1 schema containing all 5 legacy tables (relaxed nullability to exercise COALESCE safeguards)
        val helper = FrameworkSQLiteOpenHelperFactory().create(
            SupportSQLiteOpenHelper.Configuration.builder(context)
                .name(dbName)
                .callback(object : SupportSQLiteOpenHelper.Callback(1) {
                    override fun onCreate(db: SupportSQLiteDatabase) {
                        db.execSQL("CREATE TABLE `cached_projects` (`id` TEXT, `userId` TEXT, `title` TEXT, `kind` TEXT, `prompt` TEXT, `code` TEXT, `language` TEXT, `aspectRatio` TEXT, `resolution` TEXT, `modelName` TEXT, `tagsCsv` TEXT, `starred` INTEGER, `updatedAtMs` INTEGER, `synced` INTEGER, PRIMARY KEY(`id`))")
                        db.execSQL("CREATE TABLE `cached_messages` (`id` TEXT, `userId` TEXT, `sessionId` TEXT, `role` TEXT, `text` TEXT, `modelName` TEXT, `attachmentLabel` TEXT, `createdAtMs` INTEGER, `synced` INTEGER, PRIMARY KEY(`id`))")
                        db.execSQL("CREATE TABLE `cached_brain_items` (`id` TEXT, `userId` TEXT, `category` TEXT, `title` TEXT, `content` TEXT, `enabled` INTEGER, `tagsCsv` TEXT, `updatedAtMs` INTEGER, `synced` INTEGER, PRIMARY KEY(`id`))")
                        db.execSQL("CREATE TABLE `cached_connectors` (`id` TEXT, `userId` TEXT, `kind` TEXT, `name` TEXT, `endpointOrRepo` TEXT, `modelId` TEXT, `description` TEXT, `enabled` INTEGER, `hasKey` INTEGER, `updatedAtMs` INTEGER, `synced` INTEGER, PRIMARY KEY(`id`))")
                        db.execSQL("CREATE TABLE `cached_deploy_records` (`id` TEXT, `userId` TEXT, `projectTitle` TEXT, `target` TEXT, `configText` TEXT, `status` TEXT, `updatedAtMs` INTEGER, `synced` INTEGER, PRIMARY KEY(`id`))")

                        // Valid rows across all 5 tables + nullable legacy values to test COALESCE + one corrupt null-PK row
                        db.execSQL("INSERT INTO cached_projects VALUES ('p1','u1',NULL,NULL,'prompt','<html/>',NULL,NULL,NULL,NULL,NULL,1,1000,1)")
                        db.execSQL("INSERT INTO cached_projects VALUES (NULL,'u1','DropMe','CODE','','','html','','','','',0,1000,0)")
                        db.execSQL("INSERT INTO cached_messages VALUES ('m1','u1',NULL,'user',NULL,NULL,NULL,1001,1)")
                        db.execSQL("INSERT INTO cached_brain_items VALUES ('b1','u1',NULL,NULL,NULL,NULL,NULL,1002,1)")
                        db.execSQL("INSERT INTO cached_connectors VALUES ('c1','u1',NULL,NULL,NULL,NULL,NULL,NULL,NULL,1003,1)")
                        db.execSQL("INSERT INTO cached_deploy_records VALUES ('d1','u1',NULL,NULL,NULL,NULL,1004,1)")
                    }
                    override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
                })
                .build()
        )
        helper.writableDatabase.close()
        helper.close()

        // Opening through Room triggers MIGRATION_1_2 -> MIGRATION_2_3 AND Room's full onValidateSchema across all 6 tables
        val migrated = Room.databaseBuilder(context, ForgeDatabase::class.java, dbName)
            .addMigrations(ForgeDatabase.MIGRATION_1_2, ForgeDatabase.MIGRATION_2_3)
            .allowMainThreadQueries()
            .build()
        try {
            val projects = migrated.projectDao().observeAll("u1").first()
            assertEquals("Null-PK corrupt row must be dropped", 1, projects.size)
            assertEquals("Untitled Project", projects.first().title)
            assertEquals("CODE", projects.first().kind)
            assertEquals("html", projects.first().language)
            assertTrue(projects.first().starred)

            val msg = migrated.messageDao().getById("u1", "m1")!!
            assertEquals("default", msg.sessionId)
            assertEquals(" ", msg.text)

            val brain = migrated.brainDao().getById("u1", "b1")!!
            assertEquals("KNOWLEDGE", brain.category)
            assertEquals("Untitled Entry", brain.title)

            val conn = migrated.connectorDao().getById("u1", "c1")!!
            assertEquals("PLUGIN", conn.kind)
            assertEquals("local", conn.endpointOrRepo)

            val dep = migrated.deployRecordDao().getById("u1", "d1")!!
            assertEquals("HTML_SINGLE", dep.target)
            assertEquals("READY", dep.status)

            // Composite PK allows identical docId for u2 without overwriting u1
            migrated.projectDao().upsert(project("p1", "User 2 Project", synced = true, uid = "u2"))
            assertEquals("Untitled Project", migrated.projectDao().getById("u1", "p1")?.title)
            assertEquals("User 2 Project", migrated.projectDao().getById("u2", "p1")?.title)

            // pending_deletes created by MIGRATION_1_2 is usable
            migrated.pendingDeleteDao().upsert(
                com.example.data.PendingDeleteEntity("u1", "projects", "p_old", 999L)
            )
            assertEquals(1, migrated.pendingDeleteDao().countForUser("u1"))
        } finally {
            migrated.close()
            context.deleteDatabase(dbName)
        }
    }

    @Test
    fun snapshotReconciler_prunesLeftoverSyncedRowIfTombstonedEvenInStaleSnapshot() {
        val plan = SnapshotReconciler.computePlan(
            incoming = listOf("tombstoned", "keep"),
            idOf = { it },
            tombstoneIds = setOf("tombstoned"),
            unsyncedLocalIds = emptySet(),
            syncedLocalIds = setOf("tombstoned", "keep")
        )
        assertEquals(listOf("keep"), plan.toUpsert)
        assertEquals(listOf("tombstoned"), plan.toDeleteIds)
    }

    @Test
    fun allFiveEntities_createUpdateMapParityAndTombstoneAllowlist() {
        val pModel = com.example.data.ForgeProject(
            title = "App",
            kind = "IMAGE",
            prompt = "p",
            code = "c",
            language = "html",
            aspectRatio = "16:9",
            resolution = "2K",
            modelName = com.example.data.AiModelCatalog.GEMINI_HYDROGEN,
            tags = listOf("tag1"),
            starred = true
        )
        val pUpd = pModel.toUpdateMap()
        assertEquals(
            setOf("title", "kind", "prompt", "code", "language", "aspectRatio", "resolution", "modelName", "tags", "starred", "updatedAt"),
            pUpd.keys
        )
        assertTrue(pModel.toCreateMap("u1").keys.containsAll(setOf("userId", "createdAt", "updatedAt")))

        assertEquals(
            setOf("userId", "sessionId", "role", "text", "modelName", "attachmentLabel", "createdAt", "updatedAt"),
            com.example.data.ChatMessage(text = "hi", attachmentLabel = "a.txt").toCreateMap("u1").keys
        )
        assertEquals(
            setOf("text", "attachmentLabel", "updatedAt"),
            com.example.data.ChatMessage(text = "hi", attachmentLabel = "a.txt").toUpdateMap().keys
        )
        assertEquals(
            setOf("category", "title", "content", "enabled", "tags", "updatedAt"),
            com.example.data.BrainItem(title = "T", content = "C").toUpdateMap().keys
        )
        assertEquals(
            setOf("name", "endpointOrRepo", "modelId", "description", "enabled", "hasKey", "updatedAt"),
            com.example.data.ConnectorItem(kind = "PROVIDER", name = "N", endpointOrRepo = "https://example.com").toUpdateMap().keys
        )
        assertEquals(
            setOf("projectTitle", "target", "configText", "status", "updatedAt"),
            com.example.data.DeployRecord(projectTitle = "P", configText = "cfg").toUpdateMap().keys
        )

        assertEquals(
            setOf("projects", "messages", "brainItems", "connectors", "deployRecords"),
            com.example.data.repository.ForgeRepository.ALLOWED_COLLECTIONS
        )
        assertTrue(com.example.data.repository.ForgeRepository.isValidFirestoreDocId("abc_123-XYZ"))
        assertFalse(com.example.data.repository.ForgeRepository.isValidFirestoreDocId("bad/doc id"))
        assertFalse(com.example.data.repository.ForgeRepository.isValidFirestoreDocId("bad.doc"))
        assertFalse(com.example.data.repository.ForgeRepository.isValidFirestoreDocId(""))
    }

    @Test
    fun offlineOutboxPages_areOwnerScopedBoundedAndDeterministic() = runTest {
        val uid = "u1"
        db.projectDao().upsertAll(
            listOf(
                project("p04", "Fourth", synced = false),
                project("p02", "Second", synced = false),
                project("p03", "Synced", synced = true),
                project("p01", "First", synced = false),
                project("p01", "Bob first", synced = false, uid = "u2")
            )
        )
        val projectFirst = db.projectDao().getUnsyncedPage(uid, "", 2)
        assertEquals(listOf("p01", "p02"), projectFirst.map { it.id })
        assertEquals(listOf("p04"), db.projectDao().getUnsyncedPage(uid, projectFirst.last().id, 2).map { it.id })
        assertTrue(db.projectDao().getUnsyncedPage(uid, "p04", 2).isEmpty())
        assertEquals(3, db.projectDao().countUnsynced(uid))

        val largeBatch = (1..26).map { index ->
            val id = "batch_${index.toString().padStart(3, '0')}"
            project(id, "Batch $index", synced = false, uid = "u_page")
        }
        db.projectDao().upsertAll(largeBatch)
        assertEquals(26, db.projectDao().countUnsynced("u_page"))
        val firstBoundedPage = db.projectDao().getUnsyncedPage("u_page", "", 25)
        assertEquals(25, firstBoundedPage.size)
        val nextBoundedPage = db.projectDao().getUnsyncedPage("u_page", firstBoundedPage.last().id, 25)
        assertEquals(listOf("batch_026"), nextBoundedPage.map { it.id })


        db.messageDao().upsertAll(
            listOf(
                com.example.data.CachedMessageEntity("m02", uid, "s1", "user", "two", "m", "", 2L, false),
                com.example.data.CachedMessageEntity("m01", uid, "s1", "user", "one", "m", "", 1L, false),
                com.example.data.CachedMessageEntity("m03", uid, "s1", "user", "synced", "m", "", 3L, true)
            )
        )
        val messageFirst = db.messageDao().getUnsyncedPage(uid, "", 1)
        assertEquals(listOf("m01"), messageFirst.map { it.id })
        assertEquals(listOf("m02"), db.messageDao().getUnsyncedPage(uid, "m01", 1).map { it.id })
        assertEquals(2, db.messageDao().countUnsynced(uid))

        db.brainDao().upsertAll(
            listOf(
                com.example.data.CachedBrainItemEntity("b02", uid, "MEMORY", "Two", "C", true, "", 2L, false),
                com.example.data.CachedBrainItemEntity("b01", uid, "MEMORY", "One", "C", true, "", 1L, false)
            )
        )
        assertEquals(listOf("b01"), db.brainDao().getUnsyncedPage(uid, "", 1).map { it.id })
        assertEquals(listOf("b02"), db.brainDao().getUnsyncedPage(uid, "b01", 1).map { it.id })
        assertEquals(2, db.brainDao().countUnsynced(uid))

        db.connectorDao().upsertAll(
            listOf(
                com.example.data.CachedConnectorEntity("c02", uid, "PLUGIN", "Two", "https://two.example", "", "", true, false, 2L, false),
                com.example.data.CachedConnectorEntity("c01", uid, "PLUGIN", "One", "https://one.example", "", "", true, false, 1L, false)
            )
        )
        assertEquals(listOf("c01"), db.connectorDao().getUnsyncedPage(uid, "", 1).map { it.id })
        assertEquals(listOf("c02"), db.connectorDao().getUnsyncedPage(uid, "c01", 1).map { it.id })
        assertEquals(2, db.connectorDao().countUnsynced(uid))

        db.deployRecordDao().upsertAll(
            listOf(
                com.example.data.CachedDeployRecordEntity("d02", uid, "Two", "DOCKER", "FROM", "READY", 2L, false),
                com.example.data.CachedDeployRecordEntity("d01", uid, "One", "DOCKER", "FROM", "READY", 1L, false)
            )
        )
        assertEquals(listOf("d01"), db.deployRecordDao().getUnsyncedPage(uid, "", 1).map { it.id })
        assertEquals(listOf("d02"), db.deployRecordDao().getUnsyncedPage(uid, "d01", 1).map { it.id })
        assertEquals(2, db.deployRecordDao().countUnsynced(uid))

        db.pendingDeleteDao().upsertAll(
            listOf(
                com.example.data.PendingDeleteEntity(uid, "projects", "p02", 2L),
                com.example.data.PendingDeleteEntity(uid, "brainItems", "b01", 1L),
                com.example.data.PendingDeleteEntity(uid, "projects", "p01", 1L),
                com.example.data.PendingDeleteEntity("u2", "messages", "m01", 1L)
            )
        )
        val tombstoneFirst = db.pendingDeleteDao().getAllForUserPage(uid, "", "", 2)
        assertEquals(listOf("brainItems/b01", "projects/p01"), tombstoneFirst.map { "${it.collectionName}/${it.docId}" })
        val tombstoneSecond = db.pendingDeleteDao().getAllForUserPage(
            uid, tombstoneFirst.last().collectionName, tombstoneFirst.last().docId, 2
        )
        assertEquals(listOf("projects/p02"), tombstoneSecond.map { "${it.collectionName}/${it.docId}" })
        assertTrue(db.pendingDeleteDao().getAllForUserPage(uid, "projects", "p02", 2).isEmpty())
        assertEquals(3, db.pendingDeleteDao().countForUser(uid))
        assertEquals(setOf("p01", "p02", "p04"), db.projectDao().getUnsyncedIds(uid).toSet())
        assertEquals(setOf("m01", "m02"), db.messageDao().getUnsyncedIds(uid).toSet())
        assertEquals(setOf("b01", "b02"), db.brainDao().getUnsyncedIds(uid).toSet())
        assertEquals(setOf("c01", "c02"), db.connectorDao().getUnsyncedIds(uid).toSet())
        assertEquals(setOf("d01", "d02"), db.deployRecordDao().getUnsyncedIds(uid).toSet())
        assertEquals(setOf("p01"), db.projectDao().getUnsyncedIds("u2").toSet())
    }

}