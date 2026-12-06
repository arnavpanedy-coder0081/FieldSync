package com.example.fieldsync.data.models

import java.util.UUID

/**
 * Roles supported in FieldSync as per PRD.
 */
enum class UserRole(val displayName: String, val description: String) {
    FIELD_WORKER("Field Worker", "Capture forms, take photos, save drafts, sync offline"),
    SUPERVISOR("Supervisor", "Review submissions, monitor team sync progress, inspect field activity"),
    ADMINISTRATOR("Administrator", "Manage forms, assignments, users, audit logs, and system data")
}

/**
 * Network Connectivity States as per PRD Section 7.2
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
 * Synchronization state for local records
 */
enum class SyncStatus {
    DRAFT,          // Local draft, incomplete
    PENDING_SYNC,   // Completed locally, waiting for sync
    SYNCING,        // Sync in progress
    SYNCED,         // Server acknowledged
    SYNC_ERROR      // Failed sync, retry needed
}

/**
 * Field Input Types supported in Survey Engine
 */
enum class FieldType {
    TEXT,
    NUMBER,
    STEPPER_COUNTER,
    SINGLE_CHOICE,
    MULTI_CHOICE,
    RATING_STARS,
    DATE_PICKER,
    PHOTO_CAPTURE,
    VOICE_NOTE,
    SIGNATURE
}

/**
 * Field Definition in a Form
 */
data class FormField(
    val id: String,
    val label: String,
    val hint: String = "",
    val type: FieldType,
    val isRequired: Boolean = false,
    val options: List<String> = emptyList(),
    val defaultValue: String = "",
    val iconName: String = "edit"
)

/**
 * Form Section grouping fields with progress tracking
 */
data class FormSection(
    val id: String,
    val title: String,
    val description: String = "",
    val fields: List<FormField>
)

/**
 * Survey Form Definition
 */
data class SurveyForm(
    val id: String,
    val title: String,
    val category: String,
    val description: String,
    val version: Int = 1,
    val estimatedMinutes: Int = 5,
    val sections: List<FormSection>
)

/**
 * Individual survey response record saved locally
 */
data class SurveyResponse(
    val recordId: String = UUID.randomUUID().toString(),
    val formId: String,
    val formTitle: String,
    val formVersion: Int = 1,
    val answers: Map<String, String> = emptyMap(), // fieldId -> value
    val attachments: List<String> = emptyList(),   // photo/audio file URIs/names
    val syncStatus: SyncStatus = SyncStatus.DRAFT,
    val currentSectionIndex: Int = 0,
    val isCompleted: Boolean = false,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
    val clientVersion: Int = 1,
    val serverVersion: Int = 0,
    val syncErrorReason: String? = null,
    val createdByWorker: String = "Field worker"
)

/**
 * Represents a atomic Sync Operation item queued for server sync
 */
data class SyncOperation(
    val operationId: String = UUID.randomUUID().toString(),
    val recordId: String,
    val formTitle: String,
    val operationType: String, // "CREATE", "UPDATE", "ATTACHMENT"
    val timestamp: Long = System.currentTimeMillis(),
    val status: SyncStatus = SyncStatus.PENDING_SYNC,
    val retryCount: Int = 0,
    val errorMessage: String? = null
)

/**
 * System Audit Event record for supervisors and admins
 */
data class AuditEvent(
    val id: String = UUID.randomUUID().toString(),
    val timestamp: Long = System.currentTimeMillis(),
    val actor: String,
    val action: String,
    val resource: String,
    val details: String
)
