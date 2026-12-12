package com.example.fieldsync.data.models

import java.util.UUID

/**
 * Roles supported in FieldSync.
 * Note: Selecting a role locally changes the workspace view; when connected to a backend,
 * server-side tokens enforce actual authorization.
 */
enum class UserRole(val displayName: String, val description: String) {
    FIELD_WORKER("Field Worker", "Capture forms, take photos, save drafts, sync offline"),
    SUPERVISOR("Supervisor", "Review submissions, monitor team sync progress, inspect field activity"),
    ADMINISTRATOR("Administrator", "Manage forms, assignments, users, audit logs, and system data")
}

/**
 * Network Connectivity & Synchronization States.
 */
enum class ConnectivityState(val label: String) {
    OFFLINE("Offline"),
    CONNECTING("Connecting..."),
    SYNCING("Syncing..."),
    SYNCED("Online & Synced"),
    SYNC_ERROR("Sync Needs Attention"),
    SYNC_UNAVAILABLE("Sync service is not configured")
}

/**
 * Synchronization state for local records and queue operations.
 */
enum class SyncStatus {
    DRAFT,
    PENDING_SYNC,
    SYNCING,
    SYNCED,
    SYNC_ERROR,
    CONFLICT
}

enum class ConflictResolutionPolicy(val label: String, val description: String) {
    MANUAL("Ask me (Manual)", "Flag conflicts for side-by-side review before overwriting"),
    CLIENT_WINS("Keep local changes", "Automatically push local edits over server version"),
    SERVER_WINS("Use server record", "Automatically accept server version on conflict")
}

enum class ThemeMode(val label: String) {
    SYSTEM("Follow System"),
    LIGHT("Light Mode"),
    DARK("Dark Mode")
}

/**
 * Field Input Types supported in the Survey Engine and Form Builder.
 */
enum class FieldType(val displayName: String) {
    TEXT("Text Input"),
    NUMBER("Numeric Input"),
    STEPPER_COUNTER("Stepper Counter"),
    SINGLE_CHOICE("Single Choice"),
    MULTI_CHOICE("Multi Choice"),
    RATING_STARS("Star Rating"),
    DATE_PICKER("Date Picker"),
    PHOTO_CAPTURE("Photo Attachment"),
    VOICE_NOTE("Voice Note"),
    SIGNATURE("Digital Signature")
}

/**
 * Field Definition in a Form.
 */
data class FormField(
    val id: String,
    val label: String,
    val hint: String = "",
    val type: FieldType,
    val isRequired: Boolean = false,
    val options: List<String> = emptyList(),
    val defaultValue: String = "",
    val iconName: String = "edit",
    val minValue: Double? = null,
    val maxValue: Double? = null,
    val maxLength: Int? = null,
    val pattern: String? = null
)

/**
 * Form Section grouping fields with progress tracking.
 */
data class FormSection(
    val id: String,
    val title: String,
    val description: String = "",
    val fields: List<FormField>
)

/**
 * Survey Form Template Definition.
 */
data class SurveyForm(
    val id: String,
    val title: String,
    val category: String,
    val description: String,
    val version: Int = 1,
    val estimatedMinutes: Int = 5,
    val sections: List<FormSection>,
    val isBuiltIn: Boolean = true,
    val createdAt: Long = 0L,
    val updatedAt: Long = 0L
)

enum class AttachmentType {
    PHOTO,
    AUDIO,
    SIGNATURE
}

enum class AttachmentUploadStatus {
    PENDING,
    UPLOADED,
    FAILED
}

data class AttachmentItem(
    val attachmentId: String = UUID.randomUUID().toString(),
    val recordId: String,
    val fieldId: String,
    val type: AttachmentType,
    val filePath: String,
    val mimeType: String,
    val sizeBytes: Long = 0L,
    val sha256Checksum: String = "",
    val durationMs: Long = 0L,
    val uploadStatus: AttachmentUploadStatus = AttachmentUploadStatus.PENDING,
    val remoteUrl: String? = null,
    val createdAt: Long = System.currentTimeMillis()
)

/**
 * Individual survey response record saved locally in Room.
 */
data class SurveyResponse(
    val recordId: String = UUID.randomUUID().toString(),
    val formId: String,
    val formTitle: String,
    val formVersion: Int = 1,
    val answers: Map<String, String> = emptyMap(),
    val attachments: List<String> = emptyList(),
    val attachmentItems: List<AttachmentItem> = emptyList(),
    val syncStatus: SyncStatus = SyncStatus.DRAFT,
    val currentSectionIndex: Int = 0,
    val isCompleted: Boolean = false,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
    val clientVersion: Int = 1,
    val serverVersion: Int = 0,
    val idempotencyKey: String = "",
    val syncErrorReason: String? = null,
    val hasConflict: Boolean = false,
    val serverPayloadJson: String? = null,
    val lastSyncedAt: Long = 0L,
    val createdByWorker: String = "Field worker"
)

/**
 * Atomic Sync Operation item queued for server synchronization.
 */
data class SyncOperation(
    val operationId: String = UUID.randomUUID().toString(),
    val recordId: String,
    val idempotencyKey: String = "",
    val formTitle: String,
    val operationType: String,
    val payloadHash: String = "",
    val timestamp: Long = System.currentTimeMillis(),
    val status: SyncStatus = SyncStatus.PENDING_SYNC,
    val retryCount: Int = 0,
    val nextAttemptAt: Long = 0L,
    val lastAttemptAt: Long = 0L,
    val errorMessage: String? = null
)

/**
 * Immutable history log of submission and synchronization attempts.
 */
data class SubmissionHistoryItem(
    val historyId: String = UUID.randomUUID().toString(),
    val recordId: String,
    val formTitle: String,
    val eventType: String,
    val timestamp: Long = System.currentTimeMillis(),
    val details: String,
    val httpStatusCode: Int? = null
)

/**
 * System Audit Event record for supervisors and administrators.
 */
data class AuditEvent(
    val id: String = UUID.randomUUID().toString(),
    val timestamp: Long = System.currentTimeMillis(),
    val actor: String,
    val action: String,
    val resource: String,
    val details: String
)

data class SyncConfig(
    val baseUrl: String = "",
    val autoSyncEnabled: Boolean = true,
    val wifiOnlySync: Boolean = false,
    val conflictPolicy: ConflictResolutionPolicy = ConflictResolutionPolicy.MANUAL,
    val hasAuthToken: Boolean = false
) {
    val isConfigured: Boolean
        get() = baseUrl.isNotBlank()
}

enum class ExportFormat(val extension: String, val mimeType: String, val label: String) {
    CSV("csv", "text/csv", "CSV Spreadsheet"),
    JSON("json", "application/json", "JSON Archive")
}

enum class RecordStatusFilter(val label: String) {
    ALL("All"),
    PENDING("Pending"),
    SYNCED("Synced"),
    ERROR("Attention"),
    CONFLICT("Conflicts")
}
