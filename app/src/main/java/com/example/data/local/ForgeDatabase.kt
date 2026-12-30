package com.example.data.local

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Transaction
import com.example.data.CachedBrainItemEntity
import com.example.data.CachedConnectorEntity
import com.example.data.CachedDeployRecordEntity
import com.example.data.CachedMessageEntity
import com.example.data.CachedProjectEntity
import com.example.data.PendingDeletionEntity
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.flow.Flow

@Dao
interface ProjectDao {
    @Query("SELECT * FROM cached_projects WHERE userId = :uid ORDER BY starred DESC, updatedAtMs DESC")
    fun observeAll(uid: String): Flow<List<CachedProjectEntity>>

    @Query("SELECT * FROM cached_projects WHERE userId = :uid AND synced = 0")
    suspend fun getUnsynced(uid: String): List<CachedProjectEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(items: List<CachedProjectEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(item: CachedProjectEntity)

    @Query("SELECT * FROM cached_projects WHERE userId = :uid AND id = :id LIMIT 1")
    suspend fun findById(uid: String, id: String): CachedProjectEntity?

    /** Marks only the uploaded snapshot; a concurrent local edit remains pending. */
    @Transaction
    suspend fun markSyncedIfUnchanged(item: CachedProjectEntity): Boolean {
        if (item.synced) return false
        val current = findById(item.userId, item.id) ?: return false
        if (current != item) return false
        upsert(item.copy(synced = true))
        return true
    }

    @Query("DELETE FROM cached_projects WHERE userId = :uid AND id = :id")
    suspend fun deleteById(uid: String, id: String)

    @Query("DELETE FROM cached_projects WHERE userId = :uid AND synced = 1")
    suspend fun clearSynced(uid: String)

    @Transaction
    suspend fun replaceSynced(uid: String, items: List<CachedProjectEntity>, excludedIds: Set<String> = emptySet()) {
        val pendingIds = getUnsynced(uid).mapTo(hashSetOf()) { it.id }
        pendingIds.addAll(excludedIds)
        clearSynced(uid)
        upsertAll(items.filter { it.userId == uid && it.id !in pendingIds })
    }
}

@Dao
interface MessageDao {
    @Query("SELECT * FROM cached_messages WHERE userId = :uid ORDER BY createdAtMs ASC")
    fun observeAll(uid: String): Flow<List<CachedMessageEntity>>

    @Query("SELECT * FROM cached_messages WHERE userId = :uid AND synced = 0")
    suspend fun getUnsynced(uid: String): List<CachedMessageEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(items: List<CachedMessageEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(item: CachedMessageEntity)

    @Query("SELECT * FROM cached_messages WHERE userId = :uid AND id = :id LIMIT 1")
    suspend fun findById(uid: String, id: String): CachedMessageEntity?

    /** Marks only the uploaded snapshot; a concurrent local edit remains pending. */
    @Transaction
    suspend fun markSyncedIfUnchanged(item: CachedMessageEntity): Boolean {
        if (item.synced) return false
        val current = findById(item.userId, item.id) ?: return false
        if (current != item) return false
        upsert(item.copy(synced = true))
        return true
    }

    @Query("DELETE FROM cached_messages WHERE userId = :uid AND id = :id")
    suspend fun deleteById(uid: String, id: String)

    @Query("DELETE FROM cached_messages WHERE userId = :uid")
    suspend fun clearUser(uid: String)

    @Query("DELETE FROM cached_messages WHERE userId = :uid AND synced = 1")
    suspend fun clearSynced(uid: String)

    @Transaction
    suspend fun replaceSynced(uid: String, items: List<CachedMessageEntity>, excludedIds: Set<String> = emptySet()) {
        val pendingIds = getUnsynced(uid).mapTo(hashSetOf()) { it.id }
        pendingIds.addAll(excludedIds)
        clearSynced(uid)
        upsertAll(items.filter { it.userId == uid && it.id !in pendingIds })
    }
}

@Dao
interface BrainDao {
    @Query("SELECT * FROM cached_brain_items WHERE userId = :uid ORDER BY updatedAtMs DESC")
    fun observeAll(uid: String): Flow<List<CachedBrainItemEntity>>

    @Query("SELECT * FROM cached_brain_items WHERE userId = :uid AND synced = 0")
    suspend fun getUnsynced(uid: String): List<CachedBrainItemEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(items: List<CachedBrainItemEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(item: CachedBrainItemEntity)

    @Query("SELECT * FROM cached_brain_items WHERE userId = :uid AND id = :id LIMIT 1")
    suspend fun findById(uid: String, id: String): CachedBrainItemEntity?

    /** Marks only the uploaded snapshot; a concurrent local edit remains pending. */
    @Transaction
    suspend fun markSyncedIfUnchanged(item: CachedBrainItemEntity): Boolean {
        if (item.synced) return false
        val current = findById(item.userId, item.id) ?: return false
        if (current != item) return false
        upsert(item.copy(synced = true))
        return true
    }

    @Query("DELETE FROM cached_brain_items WHERE userId = :uid AND id = :id")
    suspend fun deleteById(uid: String, id: String)

    @Query("DELETE FROM cached_brain_items WHERE userId = :uid AND synced = 1")
    suspend fun clearSynced(uid: String)

    @Transaction
    suspend fun replaceSynced(uid: String, items: List<CachedBrainItemEntity>, excludedIds: Set<String> = emptySet()) {
        val pendingIds = getUnsynced(uid).mapTo(hashSetOf()) { it.id }
        pendingIds.addAll(excludedIds)
        clearSynced(uid)
        upsertAll(items.filter { it.userId == uid && it.id !in pendingIds })
    }
}

@Dao
interface ConnectorDao {
    @Query("SELECT * FROM cached_connectors WHERE userId = :uid ORDER BY updatedAtMs DESC")
    fun observeAll(uid: String): Flow<List<CachedConnectorEntity>>

    @Query("SELECT * FROM cached_connectors WHERE userId = :uid AND synced = 0")
    suspend fun getUnsynced(uid: String): List<CachedConnectorEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(items: List<CachedConnectorEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(item: CachedConnectorEntity)

    @Query("SELECT * FROM cached_connectors WHERE userId = :uid AND id = :id LIMIT 1")
    suspend fun findById(uid: String, id: String): CachedConnectorEntity?

    /** Marks only the uploaded snapshot; a concurrent local edit remains pending. */
    @Transaction
    suspend fun markSyncedIfUnchanged(item: CachedConnectorEntity): Boolean {
        if (item.synced) return false
        val current = findById(item.userId, item.id) ?: return false
        if (current != item) return false
        upsert(item.copy(synced = true))
        return true
    }

    @Query("DELETE FROM cached_connectors WHERE userId = :uid AND id = :id")
    suspend fun deleteById(uid: String, id: String)

    @Query("DELETE FROM cached_connectors WHERE userId = :uid AND synced = 1")
    suspend fun clearSynced(uid: String)

    @Transaction
    suspend fun replaceSynced(uid: String, items: List<CachedConnectorEntity>, excludedIds: Set<String> = emptySet()) {
        val pendingIds = getUnsynced(uid).mapTo(hashSetOf()) { it.id }
        pendingIds.addAll(excludedIds)
        clearSynced(uid)
        upsertAll(items.filter { it.userId == uid && it.id !in pendingIds })
    }
}

@Dao
interface DeployRecordDao {
    @Query("SELECT * FROM cached_deploy_records WHERE userId = :uid ORDER BY updatedAtMs DESC")
    fun observeAll(uid: String): Flow<List<CachedDeployRecordEntity>>

    @Query("SELECT * FROM cached_deploy_records WHERE userId = :uid AND synced = 0")
    suspend fun getUnsynced(uid: String): List<CachedDeployRecordEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(items: List<CachedDeployRecordEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(item: CachedDeployRecordEntity)

    @Query("SELECT * FROM cached_deploy_records WHERE userId = :uid AND id = :id LIMIT 1")
    suspend fun findById(uid: String, id: String): CachedDeployRecordEntity?

    /** Marks only the uploaded snapshot; a concurrent local edit remains pending. */
    @Transaction
    suspend fun markSyncedIfUnchanged(item: CachedDeployRecordEntity): Boolean {
        if (item.synced) return false
        val current = findById(item.userId, item.id) ?: return false
        if (current != item) return false
        upsert(item.copy(synced = true))
        return true
    }

    @Query("DELETE FROM cached_deploy_records WHERE userId = :uid AND id = :id")
    suspend fun deleteById(uid: String, id: String)

    @Query("DELETE FROM cached_deploy_records WHERE userId = :uid AND synced = 1")
    suspend fun clearSynced(uid: String)

    @Transaction
    suspend fun replaceSynced(uid: String, items: List<CachedDeployRecordEntity>, excludedIds: Set<String> = emptySet()) {
        val pendingIds = getUnsynced(uid).mapTo(hashSetOf()) { it.id }
        pendingIds.addAll(excludedIds)
        clearSynced(uid)
        upsertAll(items.filter { it.userId == uid && it.id !in pendingIds })
    }
}

@Dao
interface PendingDeletionDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun enqueue(item: PendingDeletionEntity)

    @Query("SELECT * FROM pending_deletions WHERE userId = :uid ORDER BY createdAtMs ASC")
    suspend fun getForUser(uid: String): List<PendingDeletionEntity>

    @Query("SELECT documentId FROM pending_deletions WHERE userId = :uid AND collectionName = :collectionName")
    suspend fun getDocumentIds(uid: String, collectionName: String): List<String>

    @Query("DELETE FROM pending_deletions WHERE userId = :uid AND collectionName = :collectionName AND documentId = :documentId")
    suspend fun remove(uid: String, collectionName: String, documentId: String)

    @Query("SELECT COUNT(*) FROM pending_deletions WHERE userId = :uid")
    suspend fun countForUser(uid: String): Int
}

@Database(
    entities = [
        CachedProjectEntity::class,
        CachedMessageEntity::class,
        CachedBrainItemEntity::class,
        CachedConnectorEntity::class,
        CachedDeployRecordEntity::class,
        PendingDeletionEntity::class
    ],
    version = 3,
    exportSchema = false
)
abstract class ForgeDatabase : RoomDatabase() {
    abstract fun projectDao(): ProjectDao
    abstract fun messageDao(): MessageDao
    abstract fun brainDao(): BrainDao
    abstract fun connectorDao(): ConnectorDao
    abstract fun deployRecordDao(): DeployRecordDao
    abstract fun pendingDeletionDao(): PendingDeletionDao

    companion object {
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS pending_deletions (
                        userId TEXT NOT NULL,
                        collectionName TEXT NOT NULL,
                        documentId TEXT NOT NULL,
                        createdAtMs INTEGER NOT NULL,
                        PRIMARY KEY(userId, collectionName, documentId)
                    )
                    """.trimIndent()
                )
            }
        }

        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                val tables = listOf(
                    "cached_projects" to "id TEXT NOT NULL, userId TEXT NOT NULL, title TEXT NOT NULL, kind TEXT NOT NULL, prompt TEXT NOT NULL, code TEXT NOT NULL, language TEXT NOT NULL, aspectRatio TEXT NOT NULL, resolution TEXT NOT NULL, modelName TEXT NOT NULL, tagsCsv TEXT NOT NULL, starred INTEGER NOT NULL, updatedAtMs INTEGER NOT NULL, synced INTEGER NOT NULL",
                    "cached_messages" to "id TEXT NOT NULL, userId TEXT NOT NULL, sessionId TEXT NOT NULL, role TEXT NOT NULL, text TEXT NOT NULL, modelName TEXT NOT NULL, attachmentLabel TEXT NOT NULL, createdAtMs INTEGER NOT NULL, synced INTEGER NOT NULL",
                    "cached_brain_items" to "id TEXT NOT NULL, userId TEXT NOT NULL, category TEXT NOT NULL, title TEXT NOT NULL, content TEXT NOT NULL, enabled INTEGER NOT NULL, tagsCsv TEXT NOT NULL, updatedAtMs INTEGER NOT NULL, synced INTEGER NOT NULL",
                    "cached_connectors" to "id TEXT NOT NULL, userId TEXT NOT NULL, kind TEXT NOT NULL, name TEXT NOT NULL, endpointOrRepo TEXT NOT NULL, modelId TEXT NOT NULL, description TEXT NOT NULL, enabled INTEGER NOT NULL, hasKey INTEGER NOT NULL, updatedAtMs INTEGER NOT NULL, synced INTEGER NOT NULL",
                    "cached_deploy_records" to "id TEXT NOT NULL, userId TEXT NOT NULL, projectTitle TEXT NOT NULL, target TEXT NOT NULL, configText TEXT NOT NULL, status TEXT NOT NULL, updatedAtMs INTEGER NOT NULL, synced INTEGER NOT NULL"
                )
                tables.forEach { (table, columns) ->
                    val replacement = "${table}_v3"
                    db.execSQL("CREATE TABLE IF NOT EXISTS `$replacement` ($columns, PRIMARY KEY(userId, id))")
                    db.execSQL("INSERT OR REPLACE INTO `$replacement` SELECT * FROM `$table`")
                    db.execSQL("DROP TABLE `$table`")
                    db.execSQL("ALTER TABLE `$replacement` RENAME TO `$table`")
                }
            }
        }

        @Volatile
        private var INSTANCE: ForgeDatabase? = null

        fun getInstance(context: Context): ForgeDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    ForgeDatabase::class.java,
                    "forge_studio_offline.db"
                ).addMigrations(MIGRATION_1_2, MIGRATION_2_3).build().also { INSTANCE = it }
            }
        }
    }
}
