package com.example.data.local

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import android.content.Context
import com.example.data.CachedProjectEntity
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

    private fun project(id: String, title: String, synced: Boolean) = CachedProjectEntity(
        id = id,
        userId = "user-1",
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
