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
            modelName = "gemini-4-hydrogen",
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
            getUnsyncedIds = { db.projectDao().getUnsynced(uid).mapTo(mutableSetOf()) { it.id } },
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
            getUnsyncedIds = { db.projectDao().getUnsynced(uid).mapTo(mutableSetOf()) { it.id } },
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
}
