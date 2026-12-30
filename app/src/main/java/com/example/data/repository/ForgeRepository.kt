package com.example.data.repository

import android.content.Context
import com.example.R
import com.example.core.OperationType
import com.example.core.handleFirestoreError
import com.example.data.BrainCategory
import com.example.data.BrainItem
import com.example.data.CachedBrainItemEntity
import com.example.data.CachedConnectorEntity
import com.example.data.CachedDeployRecordEntity
import com.example.data.CachedMessageEntity
import com.example.data.CachedProjectEntity
import com.example.data.ChatMessage
import com.example.data.ConnectorItem
import com.example.data.ConnectorKind
import com.example.data.DeployRecord
import com.example.data.DeployTarget
import com.example.data.ForgeProject
import com.example.data.ProjectKind
import com.example.data.SyncStatus
import com.example.data.local.ForgeDatabase
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

/**
 * Offline-first repository combining Room local persistence with Firestore cloud sync.
 * Uses the provisioned named database R.string.firestore_database_id exclusively.
 */
class ForgeRepository(
    private val db: FirebaseFirestore,
    private val localDb: ForgeDatabase,
    private val userId: String
) {
    constructor(context: Context, userId: String) : this(
        db = FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        ),
        localDb = ForgeDatabase.getInstance(context.applicationContext),
        userId = userId
    )

    private val auth = Firebase.auth
    private val _syncStatus = MutableStateFlow(
        SyncStatus(
            isCloudConnected = false,
            lastSyncedLabel = if (auth.currentUser?.uid == userId) "Connecting…" else "Local Test Mode"
        )
    )
    val syncStatus: StateFlow<SyncStatus> = _syncStatus.asStateFlow()

    val isCloudAuthorized: Boolean
        get() = auth.currentUser?.uid?.let { it.isNotBlank() && it == userId } == true

    private fun requireUserId(): String {
        val current = auth.currentUser?.uid
        if (current.isNullOrBlank() || current != userId) {
            throw IllegalStateException("Local Test Mode — connect Google account for cloud sync.")
        }
        return current
    }

    private fun newDocId(): String = UUID.randomUUID().toString().replace("-", "").take(20)

    private fun userRoot(uid: String) = db.collection("users").document(uid)

    // --- Offline-First Observable Flows (UI always reads Room immediately!) ---

    val projectsFlow: Flow<List<CachedProjectEntity>> = localDb.projectDao().observeAll(userId)
    val messagesFlow: Flow<List<CachedMessageEntity>> = localDb.messageDao().observeAll(userId)
    val brainItemsFlow: Flow<List<CachedBrainItemEntity>> = localDb.brainDao().observeAll(userId)
    val connectorsFlow: Flow<List<CachedConnectorEntity>> = localDb.connectorDao().observeAll(userId)
    val deployRecordsFlow: Flow<List<CachedDeployRecordEntity>> = localDb.deployRecordDao().observeAll(userId)

    // --- Cloud Snapshot Sync Listeners (Mirror Firestore -> Room) ---

    fun syncProjectsFromCloud(): Flow<Unit> = flow {
        if (!isCloudAuthorized) return@flow
        val uid = requireUserId()
        val path = "users/$uid/projects"
        emitAll(
            userRoot(uid).collection("projects").snapshots()
                .map { snapshot ->
                    val items = snapshot.toObjects(
                        ForgeProject::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).map { p ->
                        CachedProjectEntity(
                            id = p.id,
                            userId = uid,
                            title = p.title,
                            kind = ProjectKind.safeParse(p.kind).name,
                            prompt = p.prompt,
                            code = p.code,
                            language = p.language,
                            aspectRatio = p.aspectRatio,
                            resolution = p.resolution,
                            modelName = p.modelName,
                            tagsCsv = p.tags.joinToString(","),
                            starred = p.starred,
                            updatedAtMs = p.updatedAt?.toDate()?.time ?: System.currentTimeMillis(),
                            synced = true
                        )
                    }
                    SnapshotReconciler.reconcileCollection(
                        db = localDb,
                        userId = uid,
                        collectionName = "projects",
                        incoming = items,
                        idOf = { it.id },
                        getUnsyncedIds = { localDb.projectDao().getUnsynced(uid).mapTo(mutableSetOf()) { it.id } },
                        getSyncedIds = { localDb.projectDao().getSyncedIds(uid).toSet() },
                        upsertAll = { localDb.projectDao().upsertAll(it) },
                        deleteById = { localDb.projectDao().deleteById(uid, it) }
                    )
                    refreshPendingCount()
                    markCloudConnected()
                }
                .catch { error -> handleStreamError(error, uid, path) }
        )
    }

    fun syncMessagesFromCloud(): Flow<Unit> = flow {
        if (!isCloudAuthorized) return@flow
        val uid = requireUserId()
        val path = "users/$uid/messages"
        emitAll(
            userRoot(uid).collection("messages").snapshots()
                .map { snapshot ->
                    val items = snapshot.toObjects(
                        ChatMessage::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).map { m ->
                        CachedMessageEntity(
                            id = m.id,
                            userId = uid,
                            sessionId = m.sessionId,
                            role = m.role,
                            text = m.text,
                            modelName = m.modelName,
                            attachmentLabel = m.attachmentLabel,
                            createdAtMs = m.createdAt?.toDate()?.time ?: System.currentTimeMillis(),
                            synced = true
                        )
                    }
                    SnapshotReconciler.reconcileCollection(
                        db = localDb,
                        userId = uid,
                        collectionName = "messages",
                        incoming = items,
                        idOf = { it.id },
                        getUnsyncedIds = { localDb.messageDao().getUnsynced(uid).mapTo(mutableSetOf()) { it.id } },
                        getSyncedIds = { localDb.messageDao().getSyncedIds(uid).toSet() },
                        upsertAll = { localDb.messageDao().upsertAll(it) },
                        deleteById = { localDb.messageDao().deleteById(uid, it) }
                    )
                    refreshPendingCount()
                    markCloudConnected()
                }
                .catch { error -> handleStreamError(error, uid, path) }
        )
    }

    fun syncBrainFromCloud(): Flow<Unit> = flow {
        if (!isCloudAuthorized) return@flow
        val uid = requireUserId()
        val path = "users/$uid/brainItems"
        emitAll(
            userRoot(uid).collection("brainItems").snapshots()
                .map { snapshot ->
                    val items = snapshot.toObjects(
                        BrainItem::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).map { b ->
                        CachedBrainItemEntity(
                            id = b.id,
                            userId = uid,
                            category = BrainCategory.safeParse(b.category).name,
                            title = b.title,
                            content = b.content,
                            enabled = b.enabled,
                            tagsCsv = b.tags.joinToString(","),
                            updatedAtMs = b.updatedAt?.toDate()?.time ?: System.currentTimeMillis(),
                            synced = true
                        )
                    }
                    SnapshotReconciler.reconcileCollection(
                        db = localDb,
                        userId = uid,
                        collectionName = "brainItems",
                        incoming = items,
                        idOf = { it.id },
                        getUnsyncedIds = { localDb.brainDao().getUnsynced(uid).mapTo(mutableSetOf()) { it.id } },
                        getSyncedIds = { localDb.brainDao().getSyncedIds(uid).toSet() },
                        upsertAll = { localDb.brainDao().upsertAll(it) },
                        deleteById = { localDb.brainDao().deleteById(uid, it) }
                    )
                    refreshPendingCount()
                    markCloudConnected()
                }
                .catch { error -> handleStreamError(error, uid, path) }
        )
    }

    fun syncConnectorsFromCloud(): Flow<Unit> = flow {
        if (!isCloudAuthorized) return@flow
        val uid = requireUserId()
        val path = "users/$uid/connectors"
        emitAll(
            userRoot(uid).collection("connectors").snapshots()
                .map { snapshot ->
                    val items = snapshot.toObjects(
                        ConnectorItem::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).map { c ->
                        CachedConnectorEntity(
                            id = c.id,
                            userId = uid,
                            kind = ConnectorKind.safeParse(c.kind).name,
                            name = c.name,
                            endpointOrRepo = c.endpointOrRepo,
                            modelId = c.modelId,
                            description = c.description,
                            enabled = c.enabled,
                            hasKey = c.hasKey,
                            updatedAtMs = c.updatedAt?.toDate()?.time ?: System.currentTimeMillis(),
                            synced = true
                        )
                    }
                    SnapshotReconciler.reconcileCollection(
                        db = localDb,
                        userId = uid,
                        collectionName = "connectors",
                        incoming = items,
                        idOf = { it.id },
                        getUnsyncedIds = { localDb.connectorDao().getUnsynced(uid).mapTo(mutableSetOf()) { it.id } },
                        getSyncedIds = { localDb.connectorDao().getSyncedIds(uid).toSet() },
                        upsertAll = { localDb.connectorDao().upsertAll(it) },
                        deleteById = { localDb.connectorDao().deleteById(uid, it) }
                    )
                    refreshPendingCount()
                    markCloudConnected()
                }
                .catch { error -> handleStreamError(error, uid, path) }
        )
    }

    fun syncDeployRecordsFromCloud(): Flow<Unit> = flow {
        if (!isCloudAuthorized) return@flow
        val uid = requireUserId()
        val path = "users/$uid/deployRecords"
        emitAll(
            userRoot(uid).collection("deployRecords").snapshots()
                .map { snapshot ->
                    val items = snapshot.toObjects(
                        DeployRecord::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).map { d ->
                        CachedDeployRecordEntity(
                            id = d.id,
                            userId = uid,
                            projectTitle = d.projectTitle,
                            target = DeployTarget.safeParse(d.target).name,
                            configText = d.configText,
                            status = d.status,
                            updatedAtMs = d.updatedAt?.toDate()?.time ?: System.currentTimeMillis(),
                            synced = true
                        )
                    }
                    SnapshotReconciler.reconcileCollection(
                        db = localDb,
                        userId = uid,
                        collectionName = "deployRecords",
                        incoming = items,
                        idOf = { it.id },
                        getUnsyncedIds = { localDb.deployRecordDao().getUnsynced(uid).mapTo(mutableSetOf()) { it.id } },
                        getSyncedIds = { localDb.deployRecordDao().getSyncedIds(uid).toSet() },
                        upsertAll = { localDb.deployRecordDao().upsertAll(it) },
                        deleteById = { localDb.deployRecordDao().deleteById(uid, it) }
                    )
                    refreshPendingCount()
                    markCloudConnected()
                }
                .catch { error -> handleStreamError(error, uid, path) }
        )
    }

    private fun handleStreamError(error: Throwable, uid: String, path: String) {
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) throw error
        val ex = firestoreError ?: (error as? Exception)
        if (ex != null && auth.currentUser?.uid == uid) {
            handleFirestoreError(ex, OperationType.LIST, path)
            _syncStatus.value = _syncStatus.value.copy(
                isCloudConnected = false,
                lastError = ex.localizedMessage ?: "Offline mode — cached locally"
            )
        }
    }

    private fun markCloudConnected() {
        val fmt = SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date())
        _syncStatus.value = _syncStatus.value.copy(
            isCloudConnected = true,
            lastSyncedLabel = "Synced $fmt",
            lastError = null
        )
    }

    // --- Seed starter plugins locally if empty (never blocks offline use) ---

    suspend fun seedDefaultPluginsIfNeeded(existingEndpoints: Set<String> = emptySet()) {
        com.example.data.EcosystemCatalog.defaultPlugins.forEach { seed ->
            if (seed.endpoint !in existingEndpoints) {
                saveConnector(
                    kind = ConnectorKind.PLUGIN,
                    name = seed.name,
                    endpointOrRepo = seed.endpoint,
                    modelId = "",
                    description = seed.description,
                    enabled = true,
                    hasKey = false
                )
            }
        }
    }

    // --- Projects CRUD (Write local immediately, push to Firestore) ---

    suspend fun saveProject(
        existingId: String? = null,
        title: String,
        kind: ProjectKind,
        prompt: String,
        code: String,
        language: String = "html",
        aspectRatio: String = "",
        resolution: String = "",
        modelName: String = "gemini-4-hydrogen",
        tags: List<String> = emptyList(),
        starred: Boolean = false
    ): Result<String> {
        val id = existingId?.takeIf { it.isNotBlank() } ?: newDocId()
        val now = System.currentTimeMillis()
        val entity = CachedProjectEntity(
            id = id,
            userId = userId,
            title = title.trim().take(120).ifBlank { "Untitled Project" },
            kind = kind.name,
            prompt = prompt.take(8000),
            code = code.take(200000),
            language = language.take(32).ifBlank { "html" },
            aspectRatio = aspectRatio.take(16),
            resolution = resolution.take(16),
            modelName = modelName.take(80),
            tagsCsv = tags.take(10).joinToString(","),
            starred = starred,
            updatedAtMs = now,
            synced = false
        )
        localDb.projectDao().upsert(entity)
        refreshPendingCount()
        if (!isCloudAuthorized) return Result.success(id)

        val path = "users/$userId/projects/$id"
        return try {
            val uid = requireUserId()
            val docRef = userRoot(uid).collection("projects").document(id)
            if (existingId.isNullOrBlank()) {
                val model = ForgeProject(
                    title = entity.title,
                    kind = entity.kind,
                    prompt = entity.prompt,
                    code = entity.code,
                    language = entity.language,
                    aspectRatio = entity.aspectRatio,
                    resolution = entity.resolution,
                    modelName = entity.modelName,
                    tags = tags.take(10),
                    starred = entity.starred
                )
                docRef.set(model.toCreateMap(uid)).await()
            } else {
                docRef.update(
                    mapOf(
                        "title" to entity.title,
                        "kind" to entity.kind,
                        "prompt" to entity.prompt,
                        "code" to entity.code,
                        "language" to entity.language,
                        "tags" to tags.take(10),
                        "starred" to entity.starred,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            localDb.projectDao().markSyncedIfMatches(entity)
            refreshPendingCount()
            markCloudConnected()
            Result.success(id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            _syncStatus.value = _syncStatus.value.copy(
                lastError = "Saved offline (will sync when online)"
            )
            Result.success(id)
        }
    }

    suspend fun toggleProjectStar(project: CachedProjectEntity): Result<Unit> {
        val updated = project.copy(starred = !project.starred, updatedAtMs = System.currentTimeMillis(), synced = false)
        localDb.projectDao().upsert(updated)
        if (!isCloudAuthorized) return Result.success(Unit)
        val path = "users/$userId/projects/${project.id}"
        return try {
            val uid = requireUserId()
            userRoot(uid).collection("projects").document(project.id)
                .update(mapOf("starred" to updated.starred, "updatedAt" to FieldValue.serverTimestamp()))
                .await()
            localDb.projectDao().markSyncedIfMatches(updated)
            refreshPendingCount()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteProject(projectId: String): Result<Unit> {
        SnapshotReconciler.queueDeleteAndRemoveLocal(
            db = localDb,
            userId = userId,
            collectionName = "projects",
            docIds = listOf(projectId),
            queueTombstones = isCloudAuthorized,
            deleteLocal = { localDb.projectDao().deleteById(userId, it) }
        )
        refreshPendingCount()
        if (!isCloudAuthorized) return Result.success(Unit)
        val path = "users/$userId/projects/$projectId"
        return try {
            val uid = requireUserId()
            userRoot(uid).collection("projects").document(projectId).delete().await()
            localDb.pendingDeleteDao().delete(uid, "projects", projectId)
            refreshPendingCount()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            _syncStatus.value = _syncStatus.value.copy(
                lastError = "Delete queued offline (will sync when online)"
            )
            Result.failure(e)
        }
    }

    // --- Chat Messages ---

    suspend fun saveMessage(
        role: String,
        text: String,
        modelName: String,
        sessionId: String = "default",
        attachmentLabel: String = ""
    ): Result<String> {
        val id = newDocId()
        val safeText = text.take(40000).ifBlank { " " }
        val entity = CachedMessageEntity(
            id = id,
            userId = userId,
            sessionId = sessionId,
            role = if (role == "model") "model" else "user",
            text = safeText,
            modelName = modelName.take(80),
            attachmentLabel = attachmentLabel.take(160),
            createdAtMs = System.currentTimeMillis(),
            synced = false
        )
        localDb.messageDao().upsert(entity)
        if (!isCloudAuthorized) return Result.success(id)
        val path = "users/$userId/messages/$id"
        return try {
            val uid = requireUserId()
            val model = ChatMessage(
                sessionId = sessionId,
                role = entity.role,
                text = entity.text,
                modelName = entity.modelName,
                attachmentLabel = entity.attachmentLabel
            )
            userRoot(uid).collection("messages").document(id).set(model.toCreateMap(uid)).await()
            localDb.messageDao().markSyncedIfMatches(entity)
            refreshPendingCount()
            markCloudConnected()
            Result.success(id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.success(id)
        }
    }

    suspend fun clearChatHistory(ids: List<String>): Result<Unit> {
        SnapshotReconciler.queueDeleteAndRemoveLocal(
            db = localDb,
            userId = userId,
            collectionName = "messages",
            docIds = ids,
            queueTombstones = isCloudAuthorized,
            deleteLocal = { localDb.messageDao().deleteById(userId, it) }
        )
        refreshPendingCount()
        if (!isCloudAuthorized) return Result.success(Unit)
        val path = "users/$userId/messages"
        return try {
            val uid = requireUserId()
            val col = userRoot(uid).collection("messages")
            var failed = 0
            ids.distinct().forEach { id ->
                try {
                    col.document(id).delete().await()
                    localDb.pendingDeleteDao().delete(uid, "messages", id)
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    failed++
                }
            }
            refreshPendingCount()
            if (failed > 0) {
                _syncStatus.value = _syncStatus.value.copy(
                    lastError = "$failed message delete(s) queued offline"
                )
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    // --- Brain Items (Knowledge, Memory, Skills) ---

    suspend fun saveBrainItem(
        existingId: String? = null,
        category: BrainCategory,
        title: String,
        content: String,
        enabled: Boolean = true,
        tags: List<String> = emptyList()
    ): Result<String> {
        val id = existingId?.takeIf { it.isNotBlank() } ?: newDocId()
        val entity = CachedBrainItemEntity(
            id = id,
            userId = userId,
            category = category.name,
            title = title.trim().take(120).ifBlank { "Untitled" },
            content = content.trim().take(24000).ifBlank { "-" },
            enabled = enabled,
            tagsCsv = tags.take(10).joinToString(","),
            updatedAtMs = System.currentTimeMillis(),
            synced = false
        )
        localDb.brainDao().upsert(entity)
        if (!isCloudAuthorized) return Result.success(id)
        val path = "users/$userId/brainItems/$id"
        return try {
            val uid = requireUserId()
            val docRef = userRoot(uid).collection("brainItems").document(id)
            if (existingId.isNullOrBlank()) {
                val model = BrainItem(
                    category = entity.category,
                    title = entity.title,
                    content = entity.content,
                    enabled = entity.enabled,
                    tags = tags.take(10)
                )
                docRef.set(model.toCreateMap(uid)).await()
            } else {
                docRef.update(
                    mapOf(
                        "category" to entity.category,
                        "title" to entity.title,
                        "content" to entity.content,
                        "enabled" to entity.enabled,
                        "tags" to tags.take(10),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            localDb.brainDao().markSyncedIfMatches(entity)
            refreshPendingCount()
            markCloudConnected()
            Result.success(id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.success(id)
        }
    }

    suspend fun toggleBrainItem(item: CachedBrainItemEntity): Result<Unit> {
        val updated = item.copy(enabled = !item.enabled, updatedAtMs = System.currentTimeMillis(), synced = false)
        localDb.brainDao().upsert(updated)
        if (!isCloudAuthorized) return Result.success(Unit)
        val path = "users/$userId/brainItems/${item.id}"
        return try {
            val uid = requireUserId()
            userRoot(uid).collection("brainItems").document(item.id)
                .update(mapOf("enabled" to updated.enabled, "updatedAt" to FieldValue.serverTimestamp()))
                .await()
            localDb.brainDao().markSyncedIfMatches(updated)
            refreshPendingCount()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteBrainItem(id: String): Result<Unit> {
        SnapshotReconciler.queueDeleteAndRemoveLocal(
            db = localDb,
            userId = userId,
            collectionName = "brainItems",
            docIds = listOf(id),
            queueTombstones = isCloudAuthorized,
            deleteLocal = { localDb.brainDao().deleteById(userId, it) }
        )
        refreshPendingCount()
        if (!isCloudAuthorized) return Result.success(Unit)
        val path = "users/$userId/brainItems/$id"
        return try {
            val uid = requireUserId()
            userRoot(uid).collection("brainItems").document(id).delete().await()
            localDb.pendingDeleteDao().delete(uid, "brainItems", id)
            refreshPendingCount()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            _syncStatus.value = _syncStatus.value.copy(
                lastError = "Delete queued offline (will sync when online)"
            )
            Result.failure(e)
        }
    }

    // --- Connectors (Providers, Plugins, GitHub Repos — no raw secrets in Firestore!) ---

    suspend fun saveConnector(
        existingId: String? = null,
        kind: ConnectorKind,
        name: String,
        endpointOrRepo: String,
        modelId: String,
        description: String,
        enabled: Boolean = true,
        hasKey: Boolean = false
    ): Result<String> {
        val id = existingId?.takeIf { it.isNotBlank() } ?: newDocId()
        val entity = CachedConnectorEntity(
            id = id,
            userId = userId,
            kind = kind.name,
            name = name.trim().take(100).ifBlank { "Connector" },
            endpointOrRepo = endpointOrRepo.trim().take(300).ifBlank { "local" },
            modelId = modelId.trim().take(120),
            description = description.trim().take(1000),
            enabled = enabled,
            hasKey = hasKey,
            updatedAtMs = System.currentTimeMillis(),
            synced = false
        )
        localDb.connectorDao().upsert(entity)
        if (!isCloudAuthorized) return Result.success(id)
        val path = "users/$userId/connectors/$id"
        return try {
            val uid = requireUserId()
            val docRef = userRoot(uid).collection("connectors").document(id)
            if (existingId.isNullOrBlank()) {
                val model = ConnectorItem(
                    kind = entity.kind,
                    name = entity.name,
                    endpointOrRepo = entity.endpointOrRepo,
                    modelId = entity.modelId,
                    description = entity.description,
                    enabled = entity.enabled,
                    hasKey = entity.hasKey
                )
                docRef.set(model.toCreateMap(uid)).await()
            } else {
                docRef.update(
                    mapOf(
                        "name" to entity.name,
                        "endpointOrRepo" to entity.endpointOrRepo,
                        "modelId" to entity.modelId,
                        "description" to entity.description,
                        "enabled" to entity.enabled,
                        "hasKey" to entity.hasKey,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            localDb.connectorDao().markSyncedIfMatches(entity)
            refreshPendingCount()
            markCloudConnected()
            Result.success(id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.success(id)
        }
    }

    suspend fun toggleConnector(item: CachedConnectorEntity): Result<Unit> {
        val updated = item.copy(enabled = !item.enabled, updatedAtMs = System.currentTimeMillis(), synced = false)
        localDb.connectorDao().upsert(updated)
        if (!isCloudAuthorized) return Result.success(Unit)
        val path = "users/$userId/connectors/${item.id}"
        return try {
            val uid = requireUserId()
            userRoot(uid).collection("connectors").document(item.id)
                .update(mapOf("enabled" to updated.enabled, "updatedAt" to FieldValue.serverTimestamp()))
                .await()
            localDb.connectorDao().markSyncedIfMatches(updated)
            refreshPendingCount()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteConnector(id: String): Result<Unit> {
        SnapshotReconciler.queueDeleteAndRemoveLocal(
            db = localDb,
            userId = userId,
            collectionName = "connectors",
            docIds = listOf(id),
            queueTombstones = isCloudAuthorized,
            deleteLocal = { localDb.connectorDao().deleteById(userId, it) }
        )
        refreshPendingCount()
        if (!isCloudAuthorized) return Result.success(Unit)
        val path = "users/$userId/connectors/$id"
        return try {
            val uid = requireUserId()
            userRoot(uid).collection("connectors").document(id).delete().await()
            localDb.pendingDeleteDao().delete(uid, "connectors", id)
            refreshPendingCount()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            _syncStatus.value = _syncStatus.value.copy(
                lastError = "Delete queued offline (will sync when online)"
            )
            Result.failure(e)
        }
    }

    // --- Deploy Records ---

    suspend fun saveDeployRecord(
        projectTitle: String,
        target: DeployTarget,
        configText: String,
        status: String = "READY"
    ): Result<String> {
        val id = newDocId()
        val entity = CachedDeployRecordEntity(
            id = id,
            userId = userId,
            projectTitle = projectTitle.trim().take(120).ifBlank { "Forge Project" },
            target = target.name,
            configText = configText.take(60000).ifBlank { "# Config" },
            status = if (status == "EXPORTED") "EXPORTED" else "READY",
            updatedAtMs = System.currentTimeMillis(),
            synced = false
        )
        localDb.deployRecordDao().upsert(entity)
        if (!isCloudAuthorized) return Result.success(id)
        val path = "users/$userId/deployRecords/$id"
        return try {
            val uid = requireUserId()
            val model = DeployRecord(
                projectTitle = entity.projectTitle,
                target = entity.target,
                configText = entity.configText,
                status = entity.status
            )
            userRoot(uid).collection("deployRecords").document(id).set(model.toCreateMap(uid)).await()
            localDb.deployRecordDao().markSyncedIfMatches(entity)
            refreshPendingCount()
            markCloudConnected()
            Result.success(id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.success(id)
        }
    }

    // --- Manual / Automatic Offline Queue Flush ---

    suspend fun pushPendingToCloud(): Result<Int> {
        if (!isCloudAuthorized) {
            refreshPendingCount()
            _syncStatus.value = _syncStatus.value.copy(
                isSyncing = false,
                isCloudConnected = false,
                lastSyncedLabel = "Local Test Mode",
                lastError = "Google Sign-In paused — all data saved locally in Room."
            )
            return Result.success(0)
        }
        _syncStatus.value = _syncStatus.value.copy(isSyncing = true, lastError = null)
        var syncedCount = 0
        var failedDeletes = 0
        return try {
            val uid = requireUserId()
            val root = userRoot(uid)

            // Flush durable offline deletes FIRST; isolate failures so one bad tombstone never starves the outbox.
            localDb.pendingDeleteDao().getAllForUser(uid).forEach { pending ->
                try {
                    root.collection(pending.collectionName).document(pending.docId).delete().await()
                    localDb.pendingDeleteDao().delete(uid, pending.collectionName, pending.docId)
                    syncedCount++
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    failedDeletes++
                }
            }

            var failedItems = 0
            suspend fun <T> replayFamily(
                items: List<T>,
                push: suspend (T) -> Boolean
            ) {
                for (item in items) {
                    try {
                        if (push(item)) syncedCount++
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Exception) {
                        failedItems++
                    }
                }
            }

            replayFamily(localDb.projectDao().getUnsynced(uid)) { p ->
                val model = ForgeProject(
                    title = p.title,
                    kind = p.kind,
                    prompt = p.prompt,
                    code = p.code,
                    language = p.language,
                    aspectRatio = p.aspectRatio,
                    resolution = p.resolution,
                    modelName = p.modelName,
                    tags = p.tagsCsv.split(",").filter { it.isNotBlank() }.take(10),
                    starred = p.starred
                )
                replayUpsert(
                    ref = root.collection("projects").document(p.id),
                    createMap = model.toCreateMap(uid),
                    updateMap = model.toUpdateMap()
                )
                localDb.projectDao().markSyncedIfMatches(p)
            }

            replayFamily(localDb.messageDao().getUnsynced(uid)) { m ->
                val model = ChatMessage(
                    sessionId = m.sessionId,
                    role = m.role,
                    text = m.text,
                    modelName = m.modelName,
                    attachmentLabel = m.attachmentLabel
                )
                replayUpsert(
                    ref = root.collection("messages").document(m.id),
                    createMap = model.toCreateMap(uid),
                    updateMap = model.toUpdateMap()
                )
                localDb.messageDao().markSyncedIfMatches(m)
            }

            replayFamily(localDb.brainDao().getUnsynced(uid)) { b ->
                val model = BrainItem(
                    category = b.category,
                    title = b.title,
                    content = b.content,
                    enabled = b.enabled,
                    tags = b.tagsCsv.split(",").filter { it.isNotBlank() }.take(10)
                )
                replayUpsert(
                    ref = root.collection("brainItems").document(b.id),
                    createMap = model.toCreateMap(uid),
                    updateMap = model.toUpdateMap()
                )
                localDb.brainDao().markSyncedIfMatches(b)
            }

            replayFamily(localDb.connectorDao().getUnsynced(uid)) { c ->
                val model = ConnectorItem(
                    kind = c.kind,
                    name = c.name,
                    endpointOrRepo = c.endpointOrRepo,
                    modelId = c.modelId,
                    description = c.description,
                    enabled = c.enabled,
                    hasKey = c.hasKey
                )
                replayUpsert(
                    ref = root.collection("connectors").document(c.id),
                    createMap = model.toCreateMap(uid),
                    updateMap = model.toUpdateMap()
                )
                localDb.connectorDao().markSyncedIfMatches(c)
            }

            replayFamily(localDb.deployRecordDao().getUnsynced(uid)) { d ->
                val model = DeployRecord(
                    projectTitle = d.projectTitle,
                    target = d.target,
                    configText = d.configText,
                    status = d.status
                )
                replayUpsert(
                    ref = root.collection("deployRecords").document(d.id),
                    createMap = model.toCreateMap(uid),
                    updateMap = model.toUpdateMap()
                )
                localDb.deployRecordDao().markSyncedIfMatches(d)
            }

            refreshPendingCount()
            val totalFailed = failedDeletes + failedItems
            if (totalFailed > 0) {
                _syncStatus.value = _syncStatus.value.copy(
                    isSyncing = false,
                    lastError = "$totalFailed offline change(s) remain queued"
                )
            } else {
                markCloudConnected()
                _syncStatus.value = _syncStatus.value.copy(isSyncing = false)
            }
            Result.success(syncedCount)
        } catch (e: CancellationException) {
            _syncStatus.value = _syncStatus.value.copy(isSyncing = false)
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "users/$userId")
            _syncStatus.value = _syncStatus.value.copy(
                isSyncing = false,
                isCloudConnected = false,
                lastError = e.localizedMessage ?: "Sync paused (offline)"
            )
            Result.failure(e)
        }
    }

    /**
     * Replays an offline mutation transactionally:
     * - Creates absent docs with full immutable `userId` and `createdAt`.
     * - Updates existing docs using explicit mutable-field allowlist so `createdAt`, `userId`,
     *   and connector `kind` stay immutable under `firestore.rules`.
     */
    private suspend fun replayUpsert(
        ref: com.google.firebase.firestore.DocumentReference,
        createMap: Map<String, Any>,
        updateMap: Map<String, Any>
    ) {
        db.runTransaction { tx ->
            if (tx.get(ref).exists()) {
                tx.update(ref, updateMap)
            } else {
                tx.set(ref, createMap)
            }
        }.await()
    }

    private suspend fun refreshPendingCount() {
        val pending =
            localDb.pendingDeleteDao().countForUser(userId) +
            localDb.projectDao().getUnsynced(userId).size +
            localDb.messageDao().getUnsynced(userId).size +
            localDb.brainDao().getUnsynced(userId).size +
            localDb.connectorDao().getUnsynced(userId).size +
            localDb.deployRecordDao().getUnsynced(userId).size
        _syncStatus.value = _syncStatus.value.copy(pendingCount = pending)
    }
}
