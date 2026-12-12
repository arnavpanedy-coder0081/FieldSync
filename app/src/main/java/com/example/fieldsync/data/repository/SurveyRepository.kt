package com.example.fieldsync.data.repository

import androidx.room.withTransaction
import com.example.fieldsync.data.local.db.AuditEventEntity
import com.example.fieldsync.data.local.db.EntityMappers.toDomain
import com.example.fieldsync.data.local.db.EntityMappers.toEntity
import com.example.fieldsync.data.local.db.FieldSyncDatabase
import com.example.fieldsync.data.local.db.SubmissionHistoryEntity
import com.example.fieldsync.data.local.db.SyncQueueEntity
import com.example.fieldsync.data.media.MediaStorageManager
import com.example.fieldsync.data.models.AttachmentItem
import com.example.fieldsync.data.models.FormSerialization
import com.example.fieldsync.data.models.SurveyResponse
import com.example.fieldsync.data.models.SyncStatus
import com.example.fieldsync.data.security.CryptoProvider
import com.example.fieldsync.data.security.Sha256
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import java.util.UUID

class SurveyRepository(
    private val database: FieldSyncDatabase,
    private val crypto: CryptoProvider,
    private val mediaStorage: MediaStorageManager
) {
    private val recordDao = database.surveyRecordDao()
    private val attachmentDao = database.attachmentDao()
    private val queueDao = database.syncQueueDao()
    private val historyDao = database.submissionHistoryDao()
    private val auditDao = database.auditEventDao()

    fun observeResponses(): Flow<List<SurveyResponse>> =
        combine(
            recordDao.observeAll(),
            attachmentDao.observeAll()
        ) { records, attachments ->
            val byRecord = attachments.map { it.toDomain() }.groupBy { it.recordId }
            records.map { entity ->
                entity.toDomain(crypto, byRecord[entity.recordId].orEmpty())
            }
        }

    suspend fun getAllResponses(): List<SurveyResponse> {
        return recordDao.getAll().map { entity ->
            val attachments = attachmentDao.getForRecord(entity.recordId).map { it.toDomain() }
            entity.toDomain(crypto, attachments)
        }
    }

    suspend fun getResponseById(recordId: String): SurveyResponse? {
        val entity = recordDao.getById(recordId) ?: return null
        val attachments = attachmentDao.getForRecord(recordId).map { it.toDomain() }
        return entity.toDomain(crypto, attachments)
    }

    suspend fun saveDraft(response: SurveyResponse, actor: String): SurveyResponse {
        val now = System.currentTimeMillis()
        val existing = recordDao.getById(response.recordId)
        val updated = response.copy(
            isCompleted = false,
            syncStatus = SyncStatus.DRAFT,
            updatedAt = now,
            clientVersion = (existing?.clientVersion ?: response.clientVersion).coerceAtLeast(1),
            createdByWorker = response.createdByWorker.ifBlank { actor }
        )
        database.withTransaction {
            recordDao.upsert(updated.toEntity(crypto))
            if (existing == null) {
                auditDao.insert(
                    AuditEventEntity(
                        id = UUID.randomUUID().toString(),
                        timestamp = now,
                        actor = actor,
                        action = "Draft Created",
                        resource = updated.formTitle,
                        details = "Record ${updated.recordId.take(8)}"
                    )
                )
            }
        }
        return updated
    }

    suspend fun submitSurvey(response: SurveyResponse, actor: String): SurveyResponse {
        val now = System.currentTimeMillis()
        val existing = recordDao.getById(response.recordId)
        val idempotencyKey = response.idempotencyKey
            .ifBlank { existing?.idempotencyKey.orEmpty() }
            .ifBlank { UUID.randomUUID().toString() }
        val nextClientVersion = (existing?.clientVersion ?: response.clientVersion) + 1
        val opType = if ((existing?.serverVersion ?: response.serverVersion) > 0) "UPDATE" else "CREATE"

        val submitted = response.copy(
            isCompleted = true,
            syncStatus = SyncStatus.PENDING_SYNC,
            updatedAt = now,
            clientVersion = nextClientVersion,
            idempotencyKey = idempotencyKey,
            syncErrorReason = null,
            hasConflict = false,
            serverPayloadJson = null
        )

        val payloadHash = Sha256.hex(FormSerialization.answersToJson(submitted.answers).toByteArray(Charsets.UTF_8))

        database.withTransaction {
            recordDao.upsert(submitted.toEntity(crypto))
            val existingQueue = queueDao.getByRecordId(submitted.recordId)
            queueDao.upsert(
                SyncQueueEntity(
                    operationId = existingQueue?.operationId ?: UUID.randomUUID().toString(),
                    recordId = submitted.recordId,
                    idempotencyKey = idempotencyKey,
                    formTitle = submitted.formTitle,
                    operationType = opType,
                    payloadHash = payloadHash,
                    timestamp = now,
                    status = SyncStatus.PENDING_SYNC.name,
                    retryCount = 0,
                    nextAttemptAt = 0L,
                    lastAttemptAt = existingQueue?.lastAttemptAt ?: 0L,
                    errorMessage = null
                )
            )
            historyDao.insert(
                SubmissionHistoryEntity(
                    historyId = UUID.randomUUID().toString(),
                    recordId = submitted.recordId,
                    formTitle = submitted.formTitle,
                    eventType = "SUBMITTED",
                    timestamp = now,
                    details = "Saved offline and queued for synchronization (v$nextClientVersion)",
                    httpStatusCode = null
                )
            )
            auditDao.insert(
                AuditEventEntity(
                    id = UUID.randomUUID().toString(),
                    timestamp = now,
                    actor = actor,
                    action = "Survey Submitted",
                    resource = submitted.formTitle,
                    details = "Record ${submitted.recordId.take(8)} queued (v$nextClientVersion)"
                )
            )
        }
        return submitted
    }

    suspend fun attachMedia(
        response: SurveyResponse,
        attachment: AttachmentItem,
        replaceExistingForField: Boolean = true
    ): SurveyResponse {
        val now = System.currentTimeMillis()
        database.withTransaction {
            // Ensure parent record exists in Room before foreign-keyed attachment insert
            val existingRecord = recordDao.getById(response.recordId)
            if (existingRecord == null) {
                recordDao.upsert(response.copy(updatedAt = now).toEntity(crypto))
            }
            if (replaceExistingForField) {
                val previous = attachmentDao.getForRecord(response.recordId)
                    .filter { it.fieldId == attachment.fieldId }
                previous.forEach { old -> mediaStorage.deleteAttachmentFile(old.filePath) }
                attachmentDao.deleteByField(response.recordId, attachment.fieldId)
            }
            attachmentDao.upsert(attachment.toEntity())

            val updatedLegacyList = response.attachments
                .filterNot { replaceExistingForField && it.startsWith("${attachment.fieldId}:") } +
                "${attachment.fieldId}:${attachment.filePath.substringAfterLast('/').substringAfterLast('\\')}"

            val updatedRecord = (getResponseById(response.recordId) ?: response).copy(
                attachments = updatedLegacyList,
                updatedAt = now
            )
            recordDao.upsert(updatedRecord.toEntity(crypto))
        }
        return getResponseById(response.recordId) ?: response
    }

    suspend fun removeAttachment(response: SurveyResponse, attachment: AttachmentItem): SurveyResponse {
        val now = System.currentTimeMillis()
        mediaStorage.deleteAttachmentFile(attachment.filePath)
        database.withTransaction {
            attachmentDao.deleteById(attachment.attachmentId)
            val updatedLegacy = response.attachments.filterNot { it.startsWith("${attachment.fieldId}:") }
            val updated = (getResponseById(response.recordId) ?: response).copy(
                attachments = updatedLegacy,
                updatedAt = now
            )
            recordDao.upsert(updated.toEntity(crypto))
        }
        return getResponseById(response.recordId) ?: response
    }

    suspend fun deleteDraft(recordId: String, actor: String): Boolean {
        val existing = recordDao.getById(recordId) ?: return false
        if (existing.isCompleted) return false
        val attachments = attachmentDao.getForRecord(recordId)
        attachments.forEach { mediaStorage.deleteAttachmentFile(it.filePath) }

        val deleted = database.withTransaction {
            queueDao.deleteByRecordId(recordId)
            val rows = recordDao.deleteDraftById(recordId)
            if (rows > 0) {
                auditDao.insert(
                    AuditEventEntity(
                        id = UUID.randomUUID().toString(),
                        timestamp = System.currentTimeMillis(),
                        actor = actor,
                        action = "Draft Discarded",
                        resource = existing.formTitle,
                        details = "Deleted draft ${recordId.take(8)}"
                    )
                )
            }
            rows > 0
        }
        return deleted
    }

    suspend fun clearAllOperationalData(actor: String) {
        mediaStorage.clearAllAttachments()
        database.withTransaction {
            queueDao.deleteAll()
            historyDao.deleteAll()
            recordDao.deleteAll()
            auditDao.deleteAll()
            auditDao.insert(
                AuditEventEntity(
                    id = UUID.randomUUID().toString(),
                    timestamp = System.currentTimeMillis(),
                    actor = actor,
                    action = "System Storage Reset",
                    resource = "Database",
                    details = "All local survey records, attachments, and sync history cleared"
                )
            )
        }
    }
}
