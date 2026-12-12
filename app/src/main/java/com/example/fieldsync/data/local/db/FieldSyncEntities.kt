package com.example.fieldsync.data.local.db

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "form_templates",
    indices = [Index(value = ["category"]), Index(value = ["updatedAt"])]
)
data class FormTemplateEntity(
    @PrimaryKey val id: String,
    val title: String,
    val category: String,
    val description: String,
    val version: Int,
    val estimatedMinutes: Int,
    val sectionsJson: String,
    val isBuiltIn: Boolean,
    val createdAt: Long,
    val updatedAt: Long
)

@Entity(
    tableName = "survey_records",
    indices = [
        Index(value = ["formId"]),
        Index(value = ["syncStatus"]),
        Index(value = ["isCompleted"]),
        Index(value = ["updatedAt"])
    ]
)
data class SurveyRecordEntity(
    @PrimaryKey val recordId: String,
    val formId: String,
    val formTitle: String,
    val formVersion: Int,
    val encryptedAnswersJson: String,
    val attachmentsJson: String,
    val syncStatus: String,
    val currentSectionIndex: Int,
    val isCompleted: Boolean,
    val createdAt: Long,
    val updatedAt: Long,
    val clientVersion: Int,
    val serverVersion: Int,
    val idempotencyKey: String,
    val syncErrorReason: String?,
    val hasConflict: Boolean,
    val encryptedServerPayloadJson: String?,
    val lastSyncedAt: Long,
    val createdByWorker: String
)

@Entity(
    tableName = "attachments",
    foreignKeys = [
        ForeignKey(
            entity = SurveyRecordEntity::class,
            parentColumns = ["recordId"],
            childColumns = ["recordId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index(value = ["recordId"]), Index(value = ["fieldId"])]
)
data class AttachmentEntity(
    @PrimaryKey val attachmentId: String,
    val recordId: String,
    val fieldId: String,
    val attachmentType: String,
    val filePath: String,
    val mimeType: String,
    val sizeBytes: Long,
    val sha256Checksum: String,
    val durationMs: Long,
    val uploadStatus: String,
    val remoteUrl: String?,
    val createdAt: Long
)

@Entity(
    tableName = "sync_queue",
    indices = [
        Index(value = ["recordId"], unique = true),
        Index(value = ["status"]),
        Index(value = ["nextAttemptAt"])
    ]
)
data class SyncQueueEntity(
    @PrimaryKey val operationId: String,
    val recordId: String,
    val idempotencyKey: String,
    val formTitle: String,
    val operationType: String,
    val payloadHash: String,
    val timestamp: Long,
    val status: String,
    val retryCount: Int,
    val nextAttemptAt: Long,
    val lastAttemptAt: Long,
    val errorMessage: String?
)

@Entity(
    tableName = "submission_history",
    indices = [Index(value = ["recordId"]), Index(value = ["timestamp"])]
)
data class SubmissionHistoryEntity(
    @PrimaryKey val historyId: String,
    val recordId: String,
    val formTitle: String,
    val eventType: String,
    val timestamp: Long,
    val details: String,
    val httpStatusCode: Int?
)

@Entity(
    tableName = "audit_events",
    indices = [Index(value = ["timestamp"])]
)
data class AuditEventEntity(
    @PrimaryKey val id: String,
    val timestamp: Long,
    val actor: String,
    val action: String,
    val resource: String,
    val details: String
)
