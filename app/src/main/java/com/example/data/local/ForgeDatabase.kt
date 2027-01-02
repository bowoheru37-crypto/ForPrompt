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
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.example.data.CachedBrainItemEntity
import com.example.data.CachedConnectorEntity
import com.example.data.CachedDeployRecordEntity
import com.example.data.CachedMessageEntity
import com.example.data.CachedProjectEntity
import com.example.data.PendingDeleteEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface ProjectDao {
    @Query("SELECT * FROM cached_projects WHERE userId = :uid ORDER BY starred DESC, updatedAtMs DESC")
    fun observeAll(uid: String): Flow<List<CachedProjectEntity>>

    @Query("SELECT * FROM cached_projects WHERE userId = :uid AND synced = 0")
    suspend fun getUnsynced(uid: String): List<CachedProjectEntity>

    @Query("SELECT COUNT(*) FROM cached_projects WHERE userId = :uid AND synced = 0")
    suspend fun countUnsynced(uid: String): Int

    @Query("SELECT * FROM cached_projects WHERE userId = :uid AND synced = 0 AND id > :afterId ORDER BY id ASC LIMIT :limit")
    suspend fun getUnsyncedPage(uid: String, afterId: String, limit: Int): List<CachedProjectEntity>

    @Query("SELECT id FROM cached_projects WHERE userId = :uid AND synced = 0")
    suspend fun getUnsyncedIds(uid: String): List<String>

    @Query("SELECT id FROM cached_projects WHERE userId = :uid AND synced = 1")
    suspend fun getSyncedIds(uid: String): List<String>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(items: List<CachedProjectEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(item: CachedProjectEntity)

    @Query("SELECT * FROM cached_projects WHERE userId = :uid AND id = :id LIMIT 1")
    suspend fun getById(uid: String, id: String): CachedProjectEntity?

    @Query("UPDATE cached_projects SET synced = 1 WHERE userId = :uid AND id = :id")
    suspend fun setSynced(uid: String, id: String): Int

    @Transaction
    suspend fun markSyncedIfMatches(snapshot: CachedProjectEntity): Boolean {
        val current = getById(snapshot.userId, snapshot.id) ?: return false
        if (current != snapshot) return false
        return setSynced(snapshot.userId, snapshot.id) > 0
    }

    @Query("DELETE FROM cached_projects WHERE userId = :uid AND id = :id")
    suspend fun deleteById(uid: String, id: String)

    @Query("DELETE FROM cached_projects WHERE userId = :uid AND synced = 1")
    suspend fun clearSynced(uid: String)
}

@Dao
interface MessageDao {
    @Query("SELECT * FROM cached_messages WHERE userId = :uid ORDER BY createdAtMs ASC")
    fun observeAll(uid: String): Flow<List<CachedMessageEntity>>

    @Query("SELECT * FROM cached_messages WHERE userId = :uid AND synced = 0")
    suspend fun getUnsynced(uid: String): List<CachedMessageEntity>

    @Query("SELECT COUNT(*) FROM cached_messages WHERE userId = :uid AND synced = 0")
    suspend fun countUnsynced(uid: String): Int

    @Query("SELECT * FROM cached_messages WHERE userId = :uid AND synced = 0 AND id > :afterId ORDER BY id ASC LIMIT :limit")
    suspend fun getUnsyncedPage(uid: String, afterId: String, limit: Int): List<CachedMessageEntity>

    @Query("SELECT id FROM cached_messages WHERE userId = :uid AND synced = 0")
    suspend fun getUnsyncedIds(uid: String): List<String>

    @Query("SELECT id FROM cached_messages WHERE userId = :uid AND synced = 1")
    suspend fun getSyncedIds(uid: String): List<String>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(items: List<CachedMessageEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(item: CachedMessageEntity)

    @Query("SELECT * FROM cached_messages WHERE userId = :uid AND id = :id LIMIT 1")
    suspend fun getById(uid: String, id: String): CachedMessageEntity?

    @Query("UPDATE cached_messages SET synced = 1 WHERE userId = :uid AND id = :id")
    suspend fun setSynced(uid: String, id: String): Int

    @Transaction
    suspend fun markSyncedIfMatches(snapshot: CachedMessageEntity): Boolean {
        val current = getById(snapshot.userId, snapshot.id) ?: return false
        if (current != snapshot) return false
        return setSynced(snapshot.userId, snapshot.id) > 0
    }

    @Query("DELETE FROM cached_messages WHERE userId = :uid AND id = :id")
    suspend fun deleteById(uid: String, id: String)

    @Query("DELETE FROM cached_messages WHERE userId = :uid")
    suspend fun clearUser(uid: String)
}

@Dao
interface BrainDao {
    @Query("SELECT * FROM cached_brain_items WHERE userId = :uid ORDER BY updatedAtMs DESC")
    fun observeAll(uid: String): Flow<List<CachedBrainItemEntity>>

    @Query("SELECT * FROM cached_brain_items WHERE userId = :uid AND synced = 0")
    suspend fun getUnsynced(uid: String): List<CachedBrainItemEntity>

    @Query("SELECT COUNT(*) FROM cached_brain_items WHERE userId = :uid AND synced = 0")
    suspend fun countUnsynced(uid: String): Int

    @Query("SELECT * FROM cached_brain_items WHERE userId = :uid AND synced = 0 AND id > :afterId ORDER BY id ASC LIMIT :limit")
    suspend fun getUnsyncedPage(uid: String, afterId: String, limit: Int): List<CachedBrainItemEntity>

    @Query("SELECT id FROM cached_brain_items WHERE userId = :uid AND synced = 0")
    suspend fun getUnsyncedIds(uid: String): List<String>

    @Query("SELECT id FROM cached_brain_items WHERE userId = :uid AND synced = 1")
    suspend fun getSyncedIds(uid: String): List<String>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(items: List<CachedBrainItemEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(item: CachedBrainItemEntity)

    @Query("SELECT * FROM cached_brain_items WHERE userId = :uid AND id = :id LIMIT 1")
    suspend fun getById(uid: String, id: String): CachedBrainItemEntity?

    @Query("UPDATE cached_brain_items SET synced = 1 WHERE userId = :uid AND id = :id")
    suspend fun setSynced(uid: String, id: String): Int

    @Transaction
    suspend fun markSyncedIfMatches(snapshot: CachedBrainItemEntity): Boolean {
        val current = getById(snapshot.userId, snapshot.id) ?: return false
        if (current != snapshot) return false
        return setSynced(snapshot.userId, snapshot.id) > 0
    }

    @Query("DELETE FROM cached_brain_items WHERE userId = :uid AND id = :id")
    suspend fun deleteById(uid: String, id: String)
}

@Dao
interface ConnectorDao {
    @Query("SELECT * FROM cached_connectors WHERE userId = :uid ORDER BY updatedAtMs DESC")
    fun observeAll(uid: String): Flow<List<CachedConnectorEntity>>

    @Query("SELECT * FROM cached_connectors WHERE userId = :uid AND synced = 0")
    suspend fun getUnsynced(uid: String): List<CachedConnectorEntity>

    @Query("SELECT COUNT(*) FROM cached_connectors WHERE userId = :uid AND synced = 0")
    suspend fun countUnsynced(uid: String): Int

    @Query("SELECT * FROM cached_connectors WHERE userId = :uid AND synced = 0 AND id > :afterId ORDER BY id ASC LIMIT :limit")
    suspend fun getUnsyncedPage(uid: String, afterId: String, limit: Int): List<CachedConnectorEntity>

    @Query("SELECT id FROM cached_connectors WHERE userId = :uid AND synced = 0")
    suspend fun getUnsyncedIds(uid: String): List<String>

    @Query("SELECT id FROM cached_connectors WHERE userId = :uid AND synced = 1")
    suspend fun getSyncedIds(uid: String): List<String>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(items: List<CachedConnectorEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(item: CachedConnectorEntity)

    @Query("SELECT * FROM cached_connectors WHERE userId = :uid AND id = :id LIMIT 1")
    suspend fun getById(uid: String, id: String): CachedConnectorEntity?

    @Query("UPDATE cached_connectors SET synced = 1 WHERE userId = :uid AND id = :id")
    suspend fun setSynced(uid: String, id: String): Int

    @Transaction
    suspend fun markSyncedIfMatches(snapshot: CachedConnectorEntity): Boolean {
        val current = getById(snapshot.userId, snapshot.id) ?: return false
        if (current != snapshot) return false
        return setSynced(snapshot.userId, snapshot.id) > 0
    }

    @Query("DELETE FROM cached_connectors WHERE userId = :uid AND id = :id")
    suspend fun deleteById(uid: String, id: String)
}

@Dao
interface DeployRecordDao {
    @Query("SELECT * FROM cached_deploy_records WHERE userId = :uid ORDER BY updatedAtMs DESC")
    fun observeAll(uid: String): Flow<List<CachedDeployRecordEntity>>

    @Query("SELECT * FROM cached_deploy_records WHERE userId = :uid AND synced = 0")
    suspend fun getUnsynced(uid: String): List<CachedDeployRecordEntity>

    @Query("SELECT COUNT(*) FROM cached_deploy_records WHERE userId = :uid AND synced = 0")
    suspend fun countUnsynced(uid: String): Int

    @Query("SELECT * FROM cached_deploy_records WHERE userId = :uid AND synced = 0 AND id > :afterId ORDER BY id ASC LIMIT :limit")
    suspend fun getUnsyncedPage(uid: String, afterId: String, limit: Int): List<CachedDeployRecordEntity>

    @Query("SELECT id FROM cached_deploy_records WHERE userId = :uid AND synced = 0")
    suspend fun getUnsyncedIds(uid: String): List<String>

    @Query("SELECT id FROM cached_deploy_records WHERE userId = :uid AND synced = 1")
    suspend fun getSyncedIds(uid: String): List<String>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(items: List<CachedDeployRecordEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(item: CachedDeployRecordEntity)

    @Query("SELECT * FROM cached_deploy_records WHERE userId = :uid AND id = :id LIMIT 1")
    suspend fun getById(uid: String, id: String): CachedDeployRecordEntity?

    @Query("UPDATE cached_deploy_records SET synced = 1 WHERE userId = :uid AND id = :id")
    suspend fun setSynced(uid: String, id: String): Int

    @Transaction
    suspend fun markSyncedIfMatches(snapshot: CachedDeployRecordEntity): Boolean {
        val current = getById(snapshot.userId, snapshot.id) ?: return false
        if (current != snapshot) return false
        return setSynced(snapshot.userId, snapshot.id) > 0
    }

    @Query("DELETE FROM cached_deploy_records WHERE userId = :uid AND id = :id")
    suspend fun deleteById(uid: String, id: String)
}

@Dao
interface PendingDeleteDao {
    @Query("SELECT * FROM pending_deletes WHERE userId = :uid ORDER BY queuedAtMs ASC")
    suspend fun getAllForUser(uid: String): List<PendingDeleteEntity>

    @Query("SELECT * FROM pending_deletes WHERE userId = :uid AND (collectionName > :afterCollection OR (collectionName = :afterCollection AND docId > :afterDocId)) ORDER BY collectionName ASC, docId ASC LIMIT :limit")
    suspend fun getAllForUserPage(
        uid: String,
        afterCollection: String,
        afterDocId: String,
        limit: Int
    ): List<PendingDeleteEntity>

    @Query("SELECT docId FROM pending_deletes WHERE userId = :uid AND collectionName = :collectionName")
    suspend fun getIds(uid: String, collectionName: String): List<String>

    @Query("SELECT COUNT(*) FROM pending_deletes WHERE userId = :uid")
    suspend fun countForUser(uid: String): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(item: PendingDeleteEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(items: List<PendingDeleteEntity>)

    @Query("DELETE FROM pending_deletes WHERE userId = :uid AND collectionName = :collectionName AND docId = :docId")
    suspend fun delete(uid: String, collectionName: String, docId: String)
}

@Database(
    entities = [
        CachedProjectEntity::class,
        CachedMessageEntity::class,
        CachedBrainItemEntity::class,
        CachedConnectorEntity::class,
        CachedDeployRecordEntity::class,
        PendingDeleteEntity::class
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
    abstract fun pendingDeleteDao(): PendingDeleteDao

    companion object {
        val MIGRATION_1_2: Migration = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `pending_deletes` (
                        `userId` TEXT NOT NULL,
                        `collectionName` TEXT NOT NULL,
                        `docId` TEXT NOT NULL,
                        `queuedAtMs` INTEGER NOT NULL,
                        PRIMARY KEY(`userId`, `collectionName`, `docId`)
                    )
                    """.trimIndent()
                )
            }
        }

        val MIGRATION_2_3: Migration = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                // Rebuild each cached table with owner-scoped composite PRIMARY KEY(userId, id)
                // and COALESCE safeguards against any legacy/corrupted NULL values.
                db.execSQL("DROP TABLE IF EXISTS `cached_projects_v3`")
                db.execSQL(
                    """
                    CREATE TABLE `cached_projects_v3` (
                        `id` TEXT NOT NULL, `userId` TEXT NOT NULL, `title` TEXT NOT NULL,
                        `kind` TEXT NOT NULL, `prompt` TEXT NOT NULL, `code` TEXT NOT NULL,
                        `language` TEXT NOT NULL, `aspectRatio` TEXT NOT NULL, `resolution` TEXT NOT NULL,
                        `modelName` TEXT NOT NULL, `tagsCsv` TEXT NOT NULL, `starred` INTEGER NOT NULL,
                        `updatedAtMs` INTEGER NOT NULL, `synced` INTEGER NOT NULL,
                        PRIMARY KEY(`userId`, `id`)
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    INSERT OR REPLACE INTO `cached_projects_v3`
                    SELECT `id`, `userId`,
                        COALESCE(`title`, 'Untitled Project'),
                        COALESCE(`kind`, 'CODE'),
                        COALESCE(`prompt`, ''),
                        COALESCE(`code`, ''),
                        COALESCE(`language`, 'html'),
                        COALESCE(`aspectRatio`, ''),
                        COALESCE(`resolution`, ''),
                        COALESCE(`modelName`, 'gemini-4-hydrogen'),
                        COALESCE(`tagsCsv`, ''),
                        COALESCE(`starred`, 0),
                        COALESCE(`updatedAtMs`, 0),
                        COALESCE(`synced`, 0)
                    FROM `cached_projects`
                    WHERE `id` IS NOT NULL AND `userId` IS NOT NULL
                    """.trimIndent()
                )
                db.execSQL("DROP TABLE `cached_projects`")
                db.execSQL("ALTER TABLE `cached_projects_v3` RENAME TO `cached_projects`")

                db.execSQL("DROP TABLE IF EXISTS `cached_messages_v3`")
                db.execSQL(
                    """
                    CREATE TABLE `cached_messages_v3` (
                        `id` TEXT NOT NULL, `userId` TEXT NOT NULL, `sessionId` TEXT NOT NULL,
                        `role` TEXT NOT NULL, `text` TEXT NOT NULL, `modelName` TEXT NOT NULL,
                        `attachmentLabel` TEXT NOT NULL, `createdAtMs` INTEGER NOT NULL, `synced` INTEGER NOT NULL,
                        PRIMARY KEY(`userId`, `id`)
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    INSERT OR REPLACE INTO `cached_messages_v3`
                    SELECT `id`, `userId`,
                        COALESCE(`sessionId`, 'default'),
                        COALESCE(`role`, 'user'),
                        COALESCE(`text`, ' '),
                        COALESCE(`modelName`, 'gemini-4-hydrogen'),
                        COALESCE(`attachmentLabel`, ''),
                        COALESCE(`createdAtMs`, 0),
                        COALESCE(`synced`, 0)
                    FROM `cached_messages`
                    WHERE `id` IS NOT NULL AND `userId` IS NOT NULL
                    """.trimIndent()
                )
                db.execSQL("DROP TABLE `cached_messages`")
                db.execSQL("ALTER TABLE `cached_messages_v3` RENAME TO `cached_messages`")

                db.execSQL("DROP TABLE IF EXISTS `cached_brain_items_v3`")
                db.execSQL(
                    """
                    CREATE TABLE `cached_brain_items_v3` (
                        `id` TEXT NOT NULL, `userId` TEXT NOT NULL, `category` TEXT NOT NULL,
                        `title` TEXT NOT NULL, `content` TEXT NOT NULL, `enabled` INTEGER NOT NULL,
                        `tagsCsv` TEXT NOT NULL, `updatedAtMs` INTEGER NOT NULL, `synced` INTEGER NOT NULL,
                        PRIMARY KEY(`userId`, `id`)
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    INSERT OR REPLACE INTO `cached_brain_items_v3`
                    SELECT `id`, `userId`,
                        COALESCE(`category`, 'KNOWLEDGE'),
                        COALESCE(`title`, 'Untitled Entry'),
                        COALESCE(`content`, '-'),
                        COALESCE(`enabled`, 1),
                        COALESCE(`tagsCsv`, ''),
                        COALESCE(`updatedAtMs`, 0),
                        COALESCE(`synced`, 0)
                    FROM `cached_brain_items`
                    WHERE `id` IS NOT NULL AND `userId` IS NOT NULL
                    """.trimIndent()
                )
                db.execSQL("DROP TABLE `cached_brain_items`")
                db.execSQL("ALTER TABLE `cached_brain_items_v3` RENAME TO `cached_brain_items`")

                db.execSQL("DROP TABLE IF EXISTS `cached_connectors_v3`")
                db.execSQL(
                    """
                    CREATE TABLE `cached_connectors_v3` (
                        `id` TEXT NOT NULL, `userId` TEXT NOT NULL, `kind` TEXT NOT NULL,
                        `name` TEXT NOT NULL, `endpointOrRepo` TEXT NOT NULL, `modelId` TEXT NOT NULL,
                        `description` TEXT NOT NULL, `enabled` INTEGER NOT NULL, `hasKey` INTEGER NOT NULL,
                        `updatedAtMs` INTEGER NOT NULL, `synced` INTEGER NOT NULL,
                        PRIMARY KEY(`userId`, `id`)
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    INSERT OR REPLACE INTO `cached_connectors_v3`
                    SELECT `id`, `userId`,
                        COALESCE(`kind`, 'PLUGIN'),
                        COALESCE(`name`, 'Connector'),
                        COALESCE(`endpointOrRepo`, 'local'),
                        COALESCE(`modelId`, ''),
                        COALESCE(`description`, ''),
                        COALESCE(`enabled`, 1),
                        COALESCE(`hasKey`, 0),
                        COALESCE(`updatedAtMs`, 0),
                        COALESCE(`synced`, 0)
                    FROM `cached_connectors`
                    WHERE `id` IS NOT NULL AND `userId` IS NOT NULL
                    """.trimIndent()
                )
                db.execSQL("DROP TABLE `cached_connectors`")
                db.execSQL("ALTER TABLE `cached_connectors_v3` RENAME TO `cached_connectors`")

                db.execSQL("DROP TABLE IF EXISTS `cached_deploy_records_v3`")
                db.execSQL(
                    """
                    CREATE TABLE `cached_deploy_records_v3` (
                        `id` TEXT NOT NULL, `userId` TEXT NOT NULL, `projectTitle` TEXT NOT NULL,
                        `target` TEXT NOT NULL, `configText` TEXT NOT NULL, `status` TEXT NOT NULL,
                        `updatedAtMs` INTEGER NOT NULL, `synced` INTEGER NOT NULL,
                        PRIMARY KEY(`userId`, `id`)
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    INSERT OR REPLACE INTO `cached_deploy_records_v3`
                    SELECT `id`, `userId`,
                        COALESCE(`projectTitle`, 'Project'),
                        COALESCE(`target`, 'HTML_SINGLE'),
                        COALESCE(`configText`, '# Config'),
                        COALESCE(`status`, 'READY'),
                        COALESCE(`updatedAtMs`, 0),
                        COALESCE(`synced`, 0)
                    FROM `cached_deploy_records`
                    WHERE `id` IS NOT NULL AND `userId` IS NOT NULL
                    """.trimIndent()
                )
                db.execSQL("DROP TABLE `cached_deploy_records`")
                db.execSQL("ALTER TABLE `cached_deploy_records_v3` RENAME TO `cached_deploy_records`")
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
