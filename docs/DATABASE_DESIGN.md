# FieldSync Database Design

FieldSync uses **Android Room** (`FieldSyncDatabase`, schema `version = 2`, `exportSchema = true` under `app/schemas/`).

## Entity-Relationship Diagram

```mermaid
erDiagram
    form_templates {
        string id PK
        string title
        string category
        string description
        int version
        int estimatedMinutes
        string sectionsJson
        boolean isBuiltIn
        long createdAt
        long updatedAt
    }

    survey_records {
        string recordId PK
        string formId
        string formTitle
        int formVersion
        string encryptedAnswersJson
        string attachmentsJson
        string syncStatus
        int currentSectionIndex
        boolean isCompleted
        long createdAt
        long updatedAt
        int clientVersion
        int serverVersion
        string idempotencyKey
        string syncErrorReason
        boolean hasConflict
        string encryptedServerPayloadJson
        long lastSyncedAt
        string createdByWorker
    }

    attachments {
        string attachmentId PK
        string recordId FK
        string fieldId
        string attachmentType
        string filePath
        string mimeType
        long sizeBytes
        string sha256Checksum
        long durationMs
        string uploadStatus
        string remoteUrl
        long createdAt
    }

    sync_queue {
        string operationId PK
        string recordId UK
        string idempotencyKey
        string formTitle
        string operationType
        string payloadHash
        long timestamp
        string status
        int retryCount
        long nextAttemptAt
        long lastAttemptAt
        string errorMessage
    }

    submission_history {
        string historyId PK
        string recordId
        string formTitle
        string eventType
        long timestamp
        string details
        int httpStatusCode
    }

    audit_events {
        string id PK
        long timestamp
        string actor
        string action
        string resource
        string details
    }

    survey_records ||--o{ attachments : "has (CASCADE DELETE)"
    survey_records ||--o| sync_queue : "queued as (UNIQUE recordId)"
    survey_records ||--o{ submission_history : "logs"
```

## Encryption at Rest

- `survey_records.encryptedAnswersJson` and `survey_records.encryptedServerPayloadJson` are encrypted using `AndroidKeystoreCryptoProvider` (`AES/GCM/NoPadding`, 256-bit key in `AndroidKeyStore`, random 12-byte IV per write, prefixed with `enc:v1:`).
- Binary media files (`attachments`) are stored in app-private `context.filesDir/attachments/` with SHA-256 integrity checksums and excluded from cloud/device backups.

## Schema Migrations & Legacy JSON Upgrade

1. **Room `MIGRATION_1_2`**:
   - Adds `lastSyncedAt INTEGER NOT NULL DEFAULT 0` to `survey_records`.
   - Creates `submission_history` with indexes on `recordId` and `timestamp`.
2. **Legacy JSON Migration (`LegacyJsonMigrator`)**:
   - Runs once on upgrade if `filesDir/fieldsync_data/{responses,sync_queue,audit_log}.json` exist.
   - Imports records, sync queue items, and audit events inside a Room transaction.
   - Any legacy record marked `SYNCED` with `serverVersion == 0` is reopened as `SYNC_ERROR` so unverified local data is never falsely reported as server-synced.
   - Archives migrated JSON files as `*.json.migrated`. If parsing fails, original files remain untouched and the error is surfaced to the user.
