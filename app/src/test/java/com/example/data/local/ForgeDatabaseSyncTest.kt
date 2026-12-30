package com.example.data.local

import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.PrimaryKey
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
    fun markSyncedIfUnchangedPreservesConcurrentEditsAcrossAllCachedFamilies() = runBlocking {
        val projects = database.projectDao()
        val originalProject = project(id = "sync-project", title = "before", synced = false)
        projects.upsert(originalProject)
        val uploadedProjectSnapshot = projects.getUnsynced("user-1").single()
        val editedProject = uploadedProjectSnapshot.copy(title = "edited during upload")
        projects.upsert(editedProject)
        assertFalse(projects.markSyncedIfUnchanged(uploadedProjectSnapshot))
        assertEquals(editedProject, projects.observeAll("user-1").first().single())
        assertTrue(projects.markSyncedIfUnchanged(editedProject))
        assertTrue(projects.observeAll("user-1").first().single().synced)

        val messages = database.messageDao()
        val originalMessage = message(id = "sync-message", createdAtMs = 10L, synced = false)
        messages.upsert(originalMessage)
        val uploadedMessageSnapshot = messages.getUnsynced("user-1").single()
        val editedMessage = uploadedMessageSnapshot.copy(text = "edited during upload")
        messages.upsert(editedMessage)
        assertFalse(messages.markSyncedIfUnchanged(uploadedMessageSnapshot))
        assertEquals(editedMessage, messages.observeAll("user-1").first().single())
        assertTrue(messages.markSyncedIfUnchanged(editedMessage))
        assertTrue(messages.observeAll("user-1").first().single().synced)

        val brain = database.brainDao()
        val originalBrain = CachedBrainItemEntity(
            "sync-brain", "user-1", "SKILL", "before", "body", true, "", 20L, false
        )
        brain.upsert(originalBrain)
        val uploadedBrainSnapshot = brain.getUnsynced("user-1").single()
        val editedBrain = uploadedBrainSnapshot.copy(title = "edited during upload")
        brain.upsert(editedBrain)
        assertFalse(brain.markSyncedIfUnchanged(uploadedBrainSnapshot))
        assertEquals(editedBrain, brain.observeAll("user-1").first().single())
        assertTrue(brain.markSyncedIfUnchanged(editedBrain))
        assertTrue(brain.observeAll("user-1").first().single().synced)

        val connectors = database.connectorDao()
        val originalConnector = CachedConnectorEntity(
            "sync-connector", "user-1", "PLUGIN", "before", "local", "", "", true, false, 30L, false
        )
        connectors.upsert(originalConnector)
        val uploadedConnectorSnapshot = connectors.getUnsynced("user-1").single()
        val editedConnector = uploadedConnectorSnapshot.copy(name = "edited during upload")
        connectors.upsert(editedConnector)
        assertFalse(connectors.markSyncedIfUnchanged(uploadedConnectorSnapshot))
        assertEquals(editedConnector, connectors.observeAll("user-1").first().single())
        assertTrue(connectors.markSyncedIfUnchanged(editedConnector))
        assertTrue(connectors.observeAll("user-1").first().single().synced)

        val deployRecords = database.deployRecordDao()
        val originalDeploy = CachedDeployRecordEntity(
            "sync-deploy", "user-1", "before", "HTML_SINGLE", "{}", "READY", 40L, false
        )
        deployRecords.upsert(originalDeploy)
        val uploadedDeploySnapshot = deployRecords.getUnsynced("user-1").single()
        val editedDeploy = uploadedDeploySnapshot.copy(projectTitle = "edited during upload")
        deployRecords.upsert(editedDeploy)
        assertFalse(deployRecords.markSyncedIfUnchanged(uploadedDeploySnapshot))
        assertEquals(editedDeploy, deployRecords.observeAll("user-1").first().single())
        assertTrue(deployRecords.markSyncedIfUnchanged(editedDeploy))
        assertTrue(deployRecords.observeAll("user-1").first().single().synced)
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
    fun versionOneRoomDatabaseMigratesAllCachedFamiliesWithoutDataLoss() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val name = "forge-migration-v1-test.db"
        context.deleteDatabase(name)
        val oldDatabase = Room.databaseBuilder(context, ForgeDatabaseV1::class.java, name)
            .allowMainThreadQueries()
            .build()
        runBlocking {
            val dao = oldDatabase.dao()
            dao.upsertProject(
                LegacyCachedProjectV1(
                    id = "project-v1",
                    userId = "user-1",
                    title = "Historical project",
                    kind = "WEB_APP",
                    prompt = "preserve this prompt",
                    code = "preserve this code",
                    language = "html",
                    aspectRatio = "16:9",
                    resolution = "720p",
                    modelName = "legacy-model",
                    tagsCsv = "legacy,migration",
                    starred = true,
                    updatedAtMs = 101L,
                    synced = false
                )
            )
            dao.upsertMessage(
                LegacyCachedMessageV1(
                    id = "message-v1",
                    userId = "user-1",
                    sessionId = "session-1",
                    role = "user",
                    text = "historical message",
                    modelName = "legacy-model",
                    attachmentLabel = "attachment.txt",
                    createdAtMs = 102L,
                    synced = true
                )
            )
            dao.upsertBrainItem(
                LegacyCachedBrainItemV1(
                    id = "brain-v1",
                    userId = "user-1",
                    category = "KNOWLEDGE",
                    title = "Historical brain item",
                    content = "preserve knowledge",
                    enabled = false,
                    tagsCsv = "legacy,brain",
                    updatedAtMs = 103L,
                    synced = false
                )
            )
            dao.upsertConnector(
                LegacyCachedConnectorV1(
                    id = "connector-v1",
                    userId = "user-1",
                    kind = "PROVIDER",
                    name = "Historical provider",
                    endpointOrRepo = "https://provider.example/v1",
                    modelId = "legacy-model",
                    description = "preserve connector",
                    enabled = true,
                    hasKey = false,
                    updatedAtMs = 104L,
                    synced = true
                )
            )
            dao.upsertDeployRecord(
                LegacyCachedDeployRecordV1(
                    id = "deploy-v1",
                    userId = "user-1",
                    projectTitle = "Historical deployment",
                    target = "HTML_SINGLE",
                    configText = "legacy deploy config",
                    status = "READY",
                    updatedAtMs = 105L,
                    synced = false
                )
            )
        }
        oldDatabase.close()

        val migrated = Room.databaseBuilder(context, ForgeDatabase::class.java, name)
            .addMigrations(ForgeDatabase.MIGRATION_1_2, ForgeDatabase.MIGRATION_2_3)
            .allowMainThreadQueries()
            .build()
        try {
            runBlocking {
                val project = migrated.projectDao().observeAll("user-1").first().single()
                assertEquals("Historical project", project.title)
                assertEquals("preserve this prompt", project.prompt)
                assertEquals("preserve this code", project.code)
                assertEquals("legacy,migration", project.tagsCsv)
                assertTrue(project.starred)
                assertFalse(project.synced)

                val message = migrated.messageDao().observeAll("user-1").first().single()
                assertEquals("historical message", message.text)
                assertEquals("session-1", message.sessionId)
                assertEquals("attachment.txt", message.attachmentLabel)

                val brain = migrated.brainDao().observeAll("user-1").first().single()
                assertEquals("Historical brain item", brain.title)
                assertEquals("preserve knowledge", brain.content)
                assertFalse(brain.enabled)

                val connector = migrated.connectorDao().observeAll("user-1").first().single()
                assertEquals("Historical provider", connector.name)
                assertEquals("https://provider.example/v1", connector.endpointOrRepo)
                assertFalse(connector.hasKey)

                val deploy = migrated.deployRecordDao().observeAll("user-1").first().single()
                assertEquals("Historical deployment", deploy.projectTitle)
                assertEquals("legacy deploy config", deploy.configText)
                assertEquals("READY", deploy.status)

                migrated.pendingDeletionDao().enqueue(
                    PendingDeletionEntity("user-1", "projects", "queued-v1", 106L)
                )
                assertEquals(1, migrated.pendingDeletionDao().countForUser("user-1"))
            }
        } finally {
            migrated.close()
            context.deleteDatabase(name)
        }
    }

    @Test
    fun versionTwoRoomDatabaseMigratesAllCachedFamiliesAndPreservesTombstones() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val name = "forge-migration-v2-test.db"
        context.deleteDatabase(name)
        val oldDatabase = Room.databaseBuilder(context, ForgeDatabaseV2::class.java, name)
            .allowMainThreadQueries()
            .build()
        runBlocking {
            val dao = oldDatabase.dao()
            dao.upsertProject(
                LegacyCachedProjectV1(
                    "project-v2", "user-2", "V2 project", "GAME", "prompt-v2", "code-v2",
                    "kotlin", "4:3", "1080p", "v2-model", "v2", false, 201L, true
                )
            )
            dao.upsertMessage(
                LegacyCachedMessageV1(
                    "message-v2", "user-2", "session-v2", "model", "V2 message",
                    "v2-model", "", 202L, true
                )
            )
            dao.upsertBrainItem(
                LegacyCachedBrainItemV1(
                    "brain-v2", "user-2", "SKILL", "V2 skill", "skill body",
                    true, "v2,skill", 203L, true
                )
            )
            dao.upsertConnector(
                LegacyCachedConnectorV1(
                    "connector-v2", "user-2", "PLUGIN", "V2 plugin", "local",
                    "plugin-model", "plugin description", false, false, 204L, true
                )
            )
            dao.upsertDeployRecord(
                LegacyCachedDeployRecordV1(
                    "deploy-v2", "user-2", "V2 deployment", "WEB_ZIP",
                    "v2 deploy config", "EXPORTED", 205L, true
                )
            )
            dao.upsertPendingDeletion(
                PendingDeletionEntity("user-2", "projects", "deleted-v2", 206L)
            )
        }
        oldDatabase.close()

        val migrated = Room.databaseBuilder(context, ForgeDatabase::class.java, name)
            .addMigrations(ForgeDatabase.MIGRATION_2_3)
            .allowMainThreadQueries()
            .build()
        try {
            runBlocking {
                assertEquals("V2 project", migrated.projectDao().observeAll("user-2").first().single().title)
                assertEquals("V2 message", migrated.messageDao().observeAll("user-2").first().single().text)
                assertEquals("V2 skill", migrated.brainDao().observeAll("user-2").first().single().title)
                assertEquals("V2 plugin", migrated.connectorDao().observeAll("user-2").first().single().name)
                assertEquals(
                    "V2 deployment",
                    migrated.deployRecordDao().observeAll("user-2").first().single().projectTitle
                )
                assertEquals(
                    listOf("deleted-v2"),
                    migrated.pendingDeletionDao().getDocumentIds("user-2", "projects")
                )
                assertEquals(1, migrated.pendingDeletionDao().countForUser("user-2"))
            }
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


@Entity(tableName = "cached_projects")
data class LegacyCachedProjectV1(
    @PrimaryKey val id: String,
    val userId: String,
    val title: String,
    val kind: String,
    val prompt: String,
    val code: String,
    val language: String,
    val aspectRatio: String,
    val resolution: String,
    val modelName: String,
    val tagsCsv: String,
    val starred: Boolean,
    val updatedAtMs: Long,
    val synced: Boolean
)

@Entity(tableName = "cached_messages")
data class LegacyCachedMessageV1(
    @PrimaryKey val id: String,
    val userId: String,
    val sessionId: String,
    val role: String,
    val text: String,
    val modelName: String,
    val attachmentLabel: String,
    val createdAtMs: Long,
    val synced: Boolean
)

@Entity(tableName = "cached_brain_items")
data class LegacyCachedBrainItemV1(
    @PrimaryKey val id: String,
    val userId: String,
    val category: String,
    val title: String,
    val content: String,
    val enabled: Boolean,
    val tagsCsv: String,
    val updatedAtMs: Long,
    val synced: Boolean
)

@Entity(tableName = "cached_connectors")
data class LegacyCachedConnectorV1(
    @PrimaryKey val id: String,
    val userId: String,
    val kind: String,
    val name: String,
    val endpointOrRepo: String,
    val modelId: String,
    val description: String,
    val enabled: Boolean,
    val hasKey: Boolean,
    val updatedAtMs: Long,
    val synced: Boolean
)

@Entity(tableName = "cached_deploy_records")
data class LegacyCachedDeployRecordV1(
    @PrimaryKey val id: String,
    val userId: String,
    val projectTitle: String,
    val target: String,
    val configText: String,
    val status: String,
    val updatedAtMs: Long,
    val synced: Boolean
)

@Dao
interface ForgeDatabaseV1Dao {
    @Insert suspend fun upsertProject(item: LegacyCachedProjectV1)
    @Insert suspend fun upsertMessage(item: LegacyCachedMessageV1)
    @Insert suspend fun upsertBrainItem(item: LegacyCachedBrainItemV1)
    @Insert suspend fun upsertConnector(item: LegacyCachedConnectorV1)
    @Insert suspend fun upsertDeployRecord(item: LegacyCachedDeployRecordV1)
}

@Dao
interface ForgeDatabaseV2Dao {
    @Insert suspend fun upsertProject(item: LegacyCachedProjectV1)
    @Insert suspend fun upsertMessage(item: LegacyCachedMessageV1)
    @Insert suspend fun upsertBrainItem(item: LegacyCachedBrainItemV1)
    @Insert suspend fun upsertConnector(item: LegacyCachedConnectorV1)
    @Insert suspend fun upsertDeployRecord(item: LegacyCachedDeployRecordV1)
    @Insert suspend fun upsertPendingDeletion(item: PendingDeletionEntity)
}

@Database(
    entities = [
        LegacyCachedProjectV1::class,
        LegacyCachedMessageV1::class,
        LegacyCachedBrainItemV1::class,
        LegacyCachedConnectorV1::class,
        LegacyCachedDeployRecordV1::class
    ],
    version = 1,
    exportSchema = false
)
abstract class ForgeDatabaseV1 : RoomDatabase() {
    abstract fun dao(): ForgeDatabaseV1Dao
}

@Database(
    entities = [
        LegacyCachedProjectV1::class,
        LegacyCachedMessageV1::class,
        LegacyCachedBrainItemV1::class,
        LegacyCachedConnectorV1::class,
        LegacyCachedDeployRecordV1::class,
        PendingDeletionEntity::class
    ],
    version = 2,
    exportSchema = false
)
abstract class ForgeDatabaseV2 : RoomDatabase() {
    abstract fun dao(): ForgeDatabaseV2Dao
}
