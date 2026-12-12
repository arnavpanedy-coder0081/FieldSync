package com.example.fieldsync.data.local.db

import com.example.fieldsync.data.models.AttachmentItem
import com.example.fieldsync.data.models.AttachmentType
import com.example.fieldsync.data.models.AttachmentUploadStatus
import com.example.fieldsync.data.models.AuditEvent
import com.example.fieldsync.data.models.FormSerialization
import com.example.fieldsync.data.models.SubmissionHistoryItem
import com.example.fieldsync.data.models.SurveyForm
import com.example.fieldsync.data.models.SurveyResponse
import com.example.fieldsync.data.models.SyncOperation
import com.example.fieldsync.data.models.SyncStatus
import com.example.fieldsync.data.security.CryptoProvider

object EntityMappers {

    fun FormTemplateEntity.toDomain(): SurveyForm = SurveyForm(
        id = id,
        title = title,
        category = category,
        description = description,
        version = version,
        estimatedMinutes = estimatedMinutes,
        sections = FormSerialization.sectionsFromJson(sectionsJson),
        isBuiltIn = isBuiltIn,
        createdAt = createdAt,
        updatedAt = updatedAt
    )

    fun SurveyForm.toEntity(): FormTemplateEntity = FormTemplateEntity(
        id = id,
        title = title,
        category = category,
        description = description,
        version = version,
        estimatedMinutes = estimatedMinutes,
        sectionsJson = FormSerialization.sectionsToJson(sections),
        isBuiltIn = isBuiltIn,
        createdAt = if (createdAt > 0L) createdAt else System.currentTimeMillis(),
        updatedAt = System.currentTimeMillis()
    )

    fun SurveyRecordEntity.toDomain(
        crypto: CryptoProvider,
        attachments: List<AttachmentItem> = emptyList()
    ): SurveyResponse {
        val decryptedAnswers = runCatching {
            FormSerialization.answersFromJson(crypto.decrypt(encryptedAnswersJson))
        }.getOrDefault(emptyMap())
        val decryptedServerPayload = encryptedServerPayloadJson?.let { encrypted ->
            runCatching { crypto.decrypt(encrypted) }.getOrNull()
        }
        val legacyAttachments = FormSerialization.stringListFromJson(attachmentsJson)
        return SurveyResponse(
            recordId = recordId,
            formId = formId,
            formTitle = formTitle,
            formVersion = formVersion,
            answers = decryptedAnswers,
            attachments = legacyAttachments,
            attachmentItems = attachments,
            syncStatus = runCatching { SyncStatus.valueOf(syncStatus) }.getOrDefault(SyncStatus.DRAFT),
            currentSectionIndex = currentSectionIndex,
            isCompleted = isCompleted,
            createdAt = createdAt,
            updatedAt = updatedAt,
            clientVersion = clientVersion,
            serverVersion = serverVersion,
            idempotencyKey = idempotencyKey,
            syncErrorReason = syncErrorReason,
            hasConflict = hasConflict,
            serverPayloadJson = decryptedServerPayload,
            lastSyncedAt = lastSyncedAt,
            createdByWorker = createdByWorker
        )
    }

    fun SurveyResponse.toEntity(crypto: CryptoProvider): SurveyRecordEntity {
        val answersJson = FormSerialization.answersToJson(answers)
        val encryptedAnswers = crypto.encrypt(answersJson)
        val encryptedConflict = serverPayloadJson?.let { crypto.encrypt(it) }
        return SurveyRecordEntity(
            recordId = recordId,
            formId = formId,
            formTitle = formTitle,
            formVersion = formVersion,
            encryptedAnswersJson = encryptedAnswers,
            attachmentsJson = FormSerialization.stringListToJson(attachments),
            syncStatus = syncStatus.name,
            currentSectionIndex = currentSectionIndex,
            isCompleted = isCompleted,
            createdAt = createdAt,
            updatedAt = updatedAt,
            clientVersion = clientVersion,
            serverVersion = serverVersion,
            idempotencyKey = idempotencyKey,
            syncErrorReason = syncErrorReason,
            hasConflict = hasConflict,
            encryptedServerPayloadJson = encryptedConflict,
            lastSyncedAt = lastSyncedAt,
            createdByWorker = createdByWorker
        )
    }

    fun AttachmentEntity.toDomain(): AttachmentItem = AttachmentItem(
        attachmentId = attachmentId,
        recordId = recordId,
        fieldId = fieldId,
        type = runCatching { AttachmentType.valueOf(attachmentType) }.getOrDefault(AttachmentType.PHOTO),
        filePath = filePath,
        mimeType = mimeType,
        sizeBytes = sizeBytes,
        sha256Checksum = sha256Checksum,
        durationMs = durationMs,
        uploadStatus = runCatching { AttachmentUploadStatus.valueOf(uploadStatus) }.getOrDefault(AttachmentUploadStatus.PENDING),
        remoteUrl = remoteUrl,
        createdAt = createdAt
    )

    fun AttachmentItem.toEntity(): AttachmentEntity = AttachmentEntity(
        attachmentId = attachmentId,
        recordId = recordId,
        fieldId = fieldId,
        attachmentType = type.name,
        filePath = filePath,
        mimeType = mimeType,
        sizeBytes = sizeBytes,
        sha256Checksum = sha256Checksum,
        durationMs = durationMs,
        uploadStatus = uploadStatus.name,
        remoteUrl = remoteUrl,
        createdAt = createdAt
    )

    fun SyncQueueEntity.toDomain(): SyncOperation = SyncOperation(
        operationId = operationId,
        recordId = recordId,
        idempotencyKey = idempotencyKey,
        formTitle = formTitle,
        operationType = operationType,
        payloadHash = payloadHash,
        timestamp = timestamp,
        status = runCatching { SyncStatus.valueOf(status) }.getOrDefault(SyncStatus.PENDING_SYNC),
        retryCount = retryCount,
        nextAttemptAt = nextAttemptAt,
        lastAttemptAt = lastAttemptAt,
        errorMessage = errorMessage
    )

    fun SyncOperation.toEntity(): SyncQueueEntity = SyncQueueEntity(
        operationId = operationId,
        recordId = recordId,
        idempotencyKey = idempotencyKey,
        formTitle = formTitle,
        operationType = operationType,
        payloadHash = payloadHash,
        timestamp = timestamp,
        status = status.name,
        retryCount = retryCount,
        nextAttemptAt = nextAttemptAt,
        lastAttemptAt = lastAttemptAt,
        errorMessage = errorMessage
    )

    fun SubmissionHistoryEntity.toDomain(): SubmissionHistoryItem = SubmissionHistoryItem(
        historyId = historyId,
        recordId = recordId,
        formTitle = formTitle,
        eventType = eventType,
        timestamp = timestamp,
        details = details,
        httpStatusCode = httpStatusCode
    )

    fun SubmissionHistoryItem.toEntity(): SubmissionHistoryEntity = SubmissionHistoryEntity(
        historyId = historyId,
        recordId = recordId,
        formTitle = formTitle,
        eventType = eventType,
        timestamp = timestamp,
        details = details,
        httpStatusCode = httpStatusCode
    )

    fun AuditEventEntity.toDomain(): AuditEvent = AuditEvent(
        id = id,
        timestamp = timestamp,
        actor = actor,
        action = action,
        resource = resource,
        details = details
    )

    fun AuditEvent.toEntity(): AuditEventEntity = AuditEventEntity(
        id = id,
        timestamp = timestamp,
        actor = actor,
        action = action,
        resource = resource,
        details = details
    )
}
