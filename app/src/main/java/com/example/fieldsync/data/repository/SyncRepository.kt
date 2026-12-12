package com.example.fieldsync.data.repository

import androidx.room.withTransaction
import com.example.fieldsync.data.local.db.AuditEventEntity
import com.example.fieldsync.data.local.db.EntityMappers.toDomain
import com.example.fieldsync.data.local.db.EntityMappers.toEntity
import com.example.fieldsync.data.local.db.FieldSyncDatabase
import com.example.fieldsync.data.local.db.SubmissionHistoryEntity
import com.example.fieldsync.data.models.AttachmentUploadStatus
import com.example.fieldsync.data.models.AuditEvent
import com.example.fieldsync.data.models.FormSerialization
import com.example.fieldsync.data.models.SubmissionHistoryItem
import com.example.fieldsync.data.models.SyncOperation
import com.example.fieldsync.data.models.SyncStatus
import com.example.fieldsync.data.security.CryptoProvider
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import org.json.JSONObject
import java.util.UUID

class SyncRepository(
    private val database: FieldSyncDatabase,
    private val crypto: CryptoProvider
) {
    private val recordDao = database.surveyRecordDao()
    private val attachmentDao = database.attachmentDao()
    private val queueDao = database.syncQueueDao()
    private val historyDao = database.submissionHistoryDao()
    private val auditDao = database.auditEventDao()

    fun observeSyncQueue(): Flow<List<SyncOperation>> =
        queueDao.observeAll().map { list -> list.map { it.toDomain() } }

    fun observeSubmissionHistory(): Flow<List<SubmissionHistoryItem>> =
        historyDao.observeRecent().map { list -> list.map { it.toDomain() } }

    fun observeAuditEvents(): Flow<List<AuditEvent>> =
        auditDao.observeRecent().map { list -> list.map { it.toDomain() } }

    suspend fun getActiveQueue(): List<SyncOperation> =
        queueDao.getActiveQueue().map { it.toDomain() }

    suspend fun markAttachmentUploaded(attachmentId: String, remoteUrl: String?) {
        attachmentDao.updateUploadStatus(
            attachmentId = attachmentId,
            status = AttachmentUploadStatus.UPLOADED.name,
            remoteUrl = remoteUrl
        )
    }

    suspend fun markSyncing(operation: SyncOperation) {
        val now = System.currentTimeMillis()
        database.withTransaction {
            queueDao.upsert(
                operation.copy(
                    status = SyncStatus.SYNCING,
                    lastAttemptAt = now
                ).toEntity()
            )
            recordDao.getById(operation.recordId)?.let { record ->
                recordDao.upsert(
                    record.copy(
                        syncStatus = SyncStatus.SYNCING.name,
                        syncErrorReason = null
                    )
                )
            }
        }
    }

    suspend fun markSyncSuccess(
        operation: SyncOperation,
        serverVersion: Int,
        syncedAt: Long,
        httpStatusCode: Int
    ) {
        database.withTransaction {
            recordDao.getById(operation.recordId)?.let { record ->
                recordDao.upsert(
                    record.copy(
                        syncStatus = SyncStatus.SYNCED.name,
                        serverVersion = serverVersion,
                        syncErrorReason = null,
                        hasConflict = false,
                        encryptedServerPayloadJson = null,
                        lastSyncedAt = syncedAt,
                        updatedAt = syncedAt
                    )
                )
            }
            queueDao.deleteByRecordId(operation.recordId)
            historyDao.insert(
                SubmissionHistoryEntity(
                    historyId = UUID.randomUUID().toString(),
                    recordId = operation.recordId,
                    formTitle = operation.formTitle,
                    eventType = "SYNC_SUCCEEDED",
                    timestamp = syncedAt,
                    details = "Synchronized with server (serverVersion=$serverVersion)",
                    httpStatusCode = httpStatusCode
                )
            )
        }
    }

    suspend fun markRetryScheduled(
        operation: SyncOperation,
        errorMessage: String,
        nextAttemptAt: Long,
        httpStatusCode: Int?
    ) {
        val now = System.currentTimeMillis()
        val nextRetryCount = operation.retryCount + 1
        database.withTransaction {
            queueDao.upsert(
                operation.copy(
                    status = SyncStatus.SYNC_ERROR,
                    retryCount = nextRetryCount,
                    nextAttemptAt = nextAttemptAt,
                    lastAttemptAt = now,
                    errorMessage = errorMessage
                ).toEntity()
            )
            recordDao.getById(operation.recordId)?.let { record ->
                recordDao.upsert(
                    record.copy(
                        syncStatus = SyncStatus.SYNC_ERROR.name,
                        syncErrorReason = errorMessage
                    )
                )
            }
            historyDao.insert(
                SubmissionHistoryEntity(
                    historyId = UUID.randomUUID().toString(),
                    recordId = operation.recordId,
                    formTitle = operation.formTitle,
                    eventType = "SYNC_FAILED",
                    timestamp = now,
                    details = "Attempt #$nextRetryCount failed: $errorMessage",
                    httpStatusCode = httpStatusCode
                )
            )
        }
    }

    suspend fun markConflictDetected(
        operation: SyncOperation,
        serverVersion: Int,
        serverPayloadJson: String,
        message: String
    ) {
        val now = System.currentTimeMillis()
        database.withTransaction {
            recordDao.getById(operation.recordId)?.let { record ->
                recordDao.upsert(
                    record.copy(
                        syncStatus = SyncStatus.CONFLICT.name,
                        serverVersion = serverVersion,
                        hasConflict = true,
                        encryptedServerPayloadJson = crypto.encrypt(serverPayloadJson),
                        syncErrorReason = message
                    )
                )
            }
            queueDao.upsert(
                operation.copy(
                    status = SyncStatus.CONFLICT,
                    lastAttemptAt = now,
                    errorMessage = message
                ).toEntity()
            )
            historyDao.insert(
                SubmissionHistoryEntity(
                    historyId = UUID.randomUUID().toString(),
                    recordId = operation.recordId,
                    formTitle = operation.formTitle,
                    eventType = "CONFLICT_DETECTED",
                    timestamp = now,
                    details = message,
                    httpStatusCode = 409
                )
            )
        }
    }

    suspend fun resolveConflictKeepLocal(recordId: String, actor: String) {
        val now = System.currentTimeMillis()
        database.withTransaction {
            val entity = recordDao.getById(recordId) ?: return@withTransaction
            val newIdempotencyKey = UUID.randomUUID().toString()
            val nextClientVersion = entity.clientVersion + 1
            recordDao.upsert(
                entity.copy(
                    syncStatus = SyncStatus.PENDING_SYNC.name,
                    clientVersion = nextClientVersion,
                    idempotencyKey = newIdempotencyKey,
                    hasConflict = false,
                    encryptedServerPayloadJson = null,
                    syncErrorReason = null,
                    updatedAt = now
                )
            )
            val existingQueue = queueDao.getByRecordId(recordId)
            queueDao.upsert(
                com.example.fieldsync.data.local.db.SyncQueueEntity(
                    operationId = existingQueue?.operationId ?: UUID.randomUUID().toString(),
                    recordId = recordId,
                    idempotencyKey = newIdempotencyKey,
                    formTitle = entity.formTitle,
                    operationType = "UPDATE",
                    payloadHash = existingQueue?.payloadHash.orEmpty(),
                    timestamp = now,
                    status = SyncStatus.PENDING_SYNC.name,
                    retryCount = 0,
                    nextAttemptAt = 0L,
                    lastAttemptAt = 0L,
                    errorMessage = null
                )
            )
            historyDao.insert(
                SubmissionHistoryEntity(
                    historyId = UUID.randomUUID().toString(),
                    recordId = recordId,
                    formTitle = entity.formTitle,
                    eventType = "CONFLICT_RESOLVED",
                    timestamp = now,
                    details = "Resolved by keeping local edits (queued as v$nextClientVersion)",
                    httpStatusCode = null
                )
            )
            auditDao.insert(
                AuditEventEntity(
                    id = UUID.randomUUID().toString(),
                    timestamp = now,
                    actor = actor,
                    action = "Conflict Resolved",
                    resource = entity.formTitle,
                    details = "Kept local record ${recordId.take(8)}"
                )
            )
        }
    }

    suspend fun resolveConflictUseServer(recordId: String, actor: String) {
        val now = System.currentTimeMillis()
        database.withTransaction {
            val entity = recordDao.getById(recordId) ?: return@withTransaction
            val serverJson = entity.encryptedServerPayloadJson?.let {
                runCatching { crypto.decrypt(it) }.getOrNull()
            }
            val parsedServerAnswers = serverJson?.let { raw ->
                runCatching {
                    val obj = JSONObject(raw)
                    val ansObj = obj.optJSONObject("answers") ?: obj
                    val map = linkedMapOf<String, String>()
                    ansObj.keys().forEach { k -> map[k] = ansObj.optString(k, "") }
                    map
                }.getOrNull()
            }

            val updatedAnswersEncrypted = if (parsedServerAnswers != null) {
                crypto.encrypt(FormSerialization.answersToJson(parsedServerAnswers))
            } else {
                entity.encryptedAnswersJson
            }

            val parsedServerVersion = serverJson?.let { raw ->
                runCatching { JSONObject(raw).optInt("serverVersion", entity.serverVersion) }.getOrNull()
            } ?: entity.serverVersion

            recordDao.upsert(
                entity.copy(
                    encryptedAnswersJson = updatedAnswersEncrypted,
                    syncStatus = SyncStatus.SYNCED.name,
                    serverVersion = parsedServerVersion.coerceAtLeast(1),
                    clientVersion = parsedServerVersion.coerceAtLeast(entity.clientVersion),
                    hasConflict = false,
                    encryptedServerPayloadJson = null,
                    syncErrorReason = null,
                    lastSyncedAt = now,
                    updatedAt = now
                )
            )
            queueDao.deleteByRecordId(recordId)
            historyDao.insert(
                SubmissionHistoryEntity(
                    historyId = UUID.randomUUID().toString(),
                    recordId = recordId,
                    formTitle = entity.formTitle,
                    eventType = "CONFLICT_RESOLVED",
                    timestamp = now,
                    details = "Resolved by accepting server version v$parsedServerVersion",
                    httpStatusCode = null
                )
            )
            auditDao.insert(
                AuditEventEntity(
                    id = UUID.randomUUID().toString(),
                    timestamp = now,
                    actor = actor,
                    action = "Conflict Resolved",
                    resource = entity.formTitle,
                    details = "Accepted server record ${recordId.take(8)}"
                )
            )
        }
    }

    suspend fun requeueAllPendingOrFailed() {
        val active = queueDao.getActiveQueue()
        val reset = active.map { op ->
            op.copy(
                status = SyncStatus.PENDING_SYNC.name,
                nextAttemptAt = 0L,
                errorMessage = null
            )
        }
        if (reset.isNotEmpty()) queueDao.upsertAll(reset)
    }

    suspend fun addAuditEvent(actor: String, action: String, resource: String, details: String) {
        auditDao.insert(
            AuditEventEntity(
                id = UUID.randomUUID().toString(),
                timestamp = System.currentTimeMillis(),
                actor = actor,
                action = action,
                resource = resource,
                details = details
            )
        )
    }
}
