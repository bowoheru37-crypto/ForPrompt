package com.example.data.local

import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.withTransaction
import androidx.test.core.app.ApplicationProvider
import android.content.Context
import com.example.data.CachedProjectEntity
import com.example.data.CachedMessageEntity
import com.example.data.CachedBrainItemEntity
import com.example.data.CachedConnectorEntity
import com.example.data.CachedDeployRecordEntity
import com.example.data.PendingDeletionEntity
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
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
@Config(sdk = [35])
class ForgeDatabaseSyncTest {

    private lateinit var database: ForgeDatabase

    @Before
    fun setUp() {
        database = Room.inMemoryDatabaseBuilder(
            ApplicationProvider.getApplicationContext<Context>(),
            ForgeDatabase::class.java
        ).allowMainThreadQueries().build()
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun cloudSnapshotRemovesStaleSyncedRowsButPreservesPendingLocalEdits() = runBlocking {
        val dao = database.projectDao()
        val pendingLocal = project(id = "pending", title = "Local edit", synced = false)
        val staleCloud = project(id = "stale", title = "Deleted remotely", synced = true)
        dao.upsertAll(listOf(pendingLocal, staleCloud))

        dao.replaceSynced(
            uid = "user-1",
            items = listOf(
                project(id = "pending", title = "Older cloud version", synced = true),
                project(id = "fresh", title = "Fresh cloud record", synced = true)
            )
        )

        val reconciled = dao.observeAll("user-1").first().associateBy { it.id }
        assertEquals(setOf("pending", "fresh"), reconciled.keys)
        assertEquals("Local edit", reconciled.getValue("pending").title)
        assertFalse(reconciled.getValue("pending").synced)
        assertTrue(reconciled.getValue("fresh").synced)

        dao.replaceSynced(uid = "user-1", items = emptyList())
        val afterEmptySnapshot = dao.observeAll("user-1").first()
        assertEquals(listOf("pending"), afterEmptySnapshot.map { it.id })
        assertEquals("Local edit", afterEmptySnapshot.single().title)
    }


    @Test
    fun identicalProjectIdsRemainIsolatedAcrossUsers() = runBlocking {
        val dao = database.projectDao()
        dao.upsertAll(
            listOf(
                project(id = "shared-document", title = "Account one", synced = true, userId = "user-1"),
                project(id = "shared-document", title = "Account two", synced = true, userId = "user-2")
            )
        )

        assertEquals("Account one", dao.observeAll("user-1").first().single().title)
        assertEquals("Account two", dao.observeAll("user-2").first().single().title)

        dao.deleteById("user-1", "shared-document")
        assertTrue(dao.observeAll("user-1").first().isEmpty())
        assertEquals("Account two", dao.observeAll("user-2").first().single().title)
    }

    @Test
    fun pendingDeletionTombstoneBlocksRemoteSnapshotUntilAcknowledged() = runBlocking {
        val dao = database.projectDao()
        val outbox = database.pendingDeletionDao()
        dao.upsertAll(
            listOf(
                project(id = "deleted", title = "Locally deleted", synced = true),
                project(id = "keep", title = "Keep", synced = true)
            )
        )
        outbox.enqueue(PendingDeletionEntity("user-1", "projects", "deleted", 10L))
        database.withTransaction {
            val tombstones = outbox.getDocumentIds("user-1", "projects").toSet()
            val remote = listOf(
                project(id = "deleted", title = "Still in cloud", synced = true),
                project(id = "keep", title = "Updated cloud value", synced = true),
                project(id = "fresh", title = "Fresh cloud record", synced = true)
            )
            dao.replaceSynced(
                uid = "user-1",
                items = remote.filterNot { it.id in tombstones },
                excludedIds = tombstones
            )
        }
        val visible = dao.observeAll("user-1").first().associateBy { it.id }
        assertEquals(setOf("keep", "fresh"), visible.keys)
        assertEquals(1, outbox.countForUser("user-1"))
        assertEquals(listOf("deleted"), outbox.getDocumentIds("user-1", "projects"))
    }

    @Test
    fun queuedChatClearKeepsMessagesCreatedAfterRequestCutoff() = runBlocking {
        val dao = database.messageDao()
        val outbox = database.pendingDeletionDao()
        outbox.enqueue(PendingDeletionEntity("user-1", "messages", "*", 100L))
        val remote = listOf(
            message(id = "before", createdAtMs = 90L, synced = true),
            message(id = "after", createdAtMs = 110L, synced = true)
        )
        val pending = outbox.getForUser("user-1").filter { it.collectionName == "messages" }
        val tombstones = pending.mapTo(hashSetOf()) { it.documentId }
        val cutoff = pending.filter { it.documentId == "*" }.maxOfOrNull { it.createdAtMs }
        val visible = remote.filterNot { item ->
            item.id in tombstones || (cutoff != null && item.createdAtMs <= cutoff)
        }
        dao.replaceSynced("user-1", visible, tombstones)

        val rows = dao.observeAll("user-1").first()
        assertEquals(listOf("after"), rows.map { it.id })
    }

    @Test
    fun versionOneFixtureUsesHistoricalSingleColumnPrimaryKey() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val name = "forge-v1-schema-fixture-test.db"
        context.deleteDatabase(name)
        val legacy = Room.databaseBuilder(context, ForgeDatabaseV1::class.java, name)
            .allowMainThreadQueries()
            .build()
        try {
            val cursor = legacy.openHelper.readableDatabase.query(
                "PRAGMA table_info('cached_projects')"
            )
            val primaryKeys = mutableSetOf<String>()
            cursor.use {
                val nameIndex = it.getColumnIndexOrThrow("name")
                val primaryKeyIndex = it.getColumnIndexOrThrow("pk")
                while (it.moveToNext()) {
                    if (it.getInt(primaryKeyIndex) > 0) {
                        primaryKeys += it.getString(nameIndex)
                    }
                }
            }
            assertEquals(setOf("id"), primaryKeys)
        } finally {
            legacy.close()
            context.deleteDatabase(name)
        }
    }

    @Test
    fun versionOneRoomDatabaseMigratesWithoutLosingCachedProjects() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val name = "forge-migration-test.db"
        context.deleteDatabase(name)
        val oldDatabase = Room.databaseBuilder(context, ForgeDatabaseV1::class.java, name)
            .allowMainThreadQueries()
            .build()
        runBlocking {
            oldDatabase.projectDao().upsert(
                project(id = "preserved", title = "Existing offline project", synced = false)
            )
        }
        oldDatabase.close()

        val migrated = Room.databaseBuilder(context, ForgeDatabase::class.java, name)
            .addMigrations(ForgeDatabase.MIGRATION_1_2, ForgeDatabase.MIGRATION_2_3)
            .allowMainThreadQueries()
            .build()
        try {
            val rows = runBlocking { migrated.projectDao().observeAll("user-1").first() }
            assertEquals("Existing offline project", rows.single().title)
            runBlocking {
                migrated.pendingDeletionDao().enqueue(
                    PendingDeletionEntity("user-1", "projects", "queued", 20L)
                )
            }
            assertEquals(1, runBlocking { migrated.pendingDeletionDao().countForUser("user-1") })
        } finally {
            migrated.close()
            context.deleteDatabase(name)
        }
    }

    private fun message(id: String, createdAtMs: Long, synced: Boolean) = CachedMessageEntity(
        id = id,
        userId = "user-1",
        sessionId = "default",
        role = "user",
        text = id,
        modelName = "test",
        attachmentLabel = "",
        createdAtMs = createdAtMs,
        synced = synced
    )

    private fun project(id: String, title: String, synced: Boolean, userId: String = "user-1") = CachedProjectEntity(
        id = id,
        userId = userId,
        title = title,
        kind = "WEB_APP",
        prompt = "",
        code = "",
        language = "html",
        aspectRatio = "",
        resolution = "",
        modelName = "test",
        tagsCsv = "",
        starred = false,
        updatedAtMs = 1L,
        synced = synced
    )
}


@Database(
    entities = [
        CachedProjectEntity::class,
        CachedMessageEntity::class,
        CachedBrainItemEntity::class,
        CachedConnectorEntity::class,
        CachedDeployRecordEntity::class
    ],
    version = 1,
    exportSchema = false
)
abstract class ForgeDatabaseV1 : RoomDatabase() {
    abstract fun projectDao(): ProjectDao
}
