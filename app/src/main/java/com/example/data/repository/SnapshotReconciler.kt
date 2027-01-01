package com.example.data.repository

import androidx.room.withTransaction
import com.example.data.PendingDeleteEntity
import com.example.data.local.ForgeDatabase

/**
 * Pure, testable reconciliation logic for offline-first Firestore -> Room sync.
 *
 * Guarantees:
 * 1. Tombstoned IDs (queued in `pending_deletes`) are never resurrected by stale snapshots.
 * 2. Unsynced local edits (`synced = 0`) are preserved until successfully pushed to Firestore.
 * 3. Previously synced local rows missing from the authoritative remote snapshot are pruned,
 *    including when the remote collection becomes empty.
 */
object SnapshotReconciler {

    fun <T> computePlan(
        incoming: List<T>,
        idOf: (T) -> String,
        tombstoneIds: Set<String>,
        unsyncedLocalIds: Set<String>,
        syncedLocalIds: Set<String>
    ): ReconcilePlan<T> {
        val remoteIds = incoming.mapTo(mutableSetOf(), idOf)
        val toUpsert = incoming.filter { item ->
            val id = idOf(item)
            id !in tombstoneIds && id !in unsyncedLocalIds
        }
        val toDelete = syncedLocalIds.filter { id ->
            (id !in remoteIds || id in tombstoneIds) && id !in unsyncedLocalIds
        }
        return ReconcilePlan(toUpsert = toUpsert, toDeleteIds = toDelete)
    }

    data class ReconcilePlan<T>(
        val toUpsert: List<T>,
        val toDeleteIds: List<String>
    )

    suspend fun <T> reconcileCollection(
        db: ForgeDatabase,
        userId: String,
        collectionName: String,
        incoming: List<T>,
        idOf: (T) -> String,
        getUnsyncedIds: suspend () -> Set<String>,
        getSyncedIds: suspend () -> Set<String>,
        upsertAll: suspend (List<T>) -> Unit,
        deleteById: suspend (String) -> Unit
    ) {
        db.withTransaction {
            val tombstones = db.pendingDeleteDao().getIds(userId, collectionName).toSet()
            val unsynced = getUnsyncedIds()
            val synced = getSyncedIds()
            val plan = computePlan(incoming, idOf, tombstones, unsynced, synced)
            if (plan.toUpsert.isNotEmpty()) upsertAll(plan.toUpsert)
            plan.toDeleteIds.forEach { deleteById(it) }
        }
    }

    suspend fun queueDeleteAndRemoveLocal(
        db: ForgeDatabase,
        userId: String,
        collectionName: String,
        docIds: List<String>,
        queueTombstones: Boolean,
        deleteLocal: suspend (String) -> Unit
    ) {
        val cleanIds = docIds.filter { it.isNotBlank() }.distinct()
        if (cleanIds.isEmpty()) return
        val now = System.currentTimeMillis()
        db.withTransaction {
            if (queueTombstones) {
                db.pendingDeleteDao().upsertAll(
                    cleanIds.map { id ->
                        PendingDeleteEntity(
                            userId = userId,
                            collectionName = collectionName,
                            docId = id,
                            queuedAtMs = now
                        )
                    }
                )
            }
            cleanIds.forEach { deleteLocal(it) }
        }
    }
}
