package com.example.fieldsync.data.local.db

import androidx.room.withTransaction
import com.example.fieldsync.data.local.db.EntityMappers.toEntity
import com.example.fieldsync.data.models.AuditEvent
import com.example.fieldsync.data.models.SurveyResponse
import com.example.fieldsync.data.models.SyncOperation
import com.example.fieldsync.data.models.SyncStatus
import com.example.fieldsync.data.security.CryptoProvider
import com.example.fieldsync.data.security.SecurePreferences
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID

/**
 * Safely migrates legacy JSON files (`filesDir/fieldsync_data/{responses,sync_queue,audit_log}.json`)
 * into Room on first upgrade.
 * - Preserves original files untouched if parsing fails.
 * - Archives successfully migrated files as `.migrated` rather than deleting.
 * - Reopens legacy `SYNCED` records that have `serverVersion == 0` as `SYNC_ERROR` so no simulated
 *   sync state is ever treated as server-acknowledged.
 */
class LegacyJsonMigrator(
    private val storageDir: File,
    private val database: FieldSyncDatabase,
    private val crypto: CryptoProvider,
    private val prefs: SecurePreferences
) {
    data class MigrationResult(
        val migratedResponses: Int = 0,
        val migratedOperations: Int = 0,
        val migratedAuditEvents: Int = 0,
        val error: String? = null
    )

    suspend fun migrateIfNeeded(): MigrationResult {
        if (prefs.isLegacyJsonMigrated()) return MigrationResult()

        val responsesFile = File(storageDir, "responses.json")
        val operationsFile = File(storageDir, "sync_queue.json")
        val auditFile = File(storageDir, "audit_log.json")

        if (!responsesFile.exists() && !operationsFile.exists() && !auditFile.exists()) {
            prefs.markLegacyJsonMigrated()
            return MigrationResult()
        }

        return try {
            val responses = if (responsesFile.exists()) parseResponses(responsesFile) else emptyList()
            val operations = if (operationsFile.exists()) parseOperations(operationsFile) else emptyList()
            val audits = if (auditFile.exists()) parseAuditEvents(auditFile) else emptyList()

            val correctedResponses = responses.map { response ->
                if (response.isCompleted && response.syncStatus == SyncStatus.SYNCED && response.serverVersion == 0) {
                    response.copy(
                        syncStatus = SyncStatus.SYNC_ERROR,
                        syncErrorReason = LEGACY_SYNC_CORRECTION_MSG,
                        idempotencyKey = response.idempotencyKey.ifBlank { UUID.randomUUID().toString() }
                    )
                } else if (response.isCompleted && response.idempotencyKey.isBlank()) {
                    response.copy(idempotencyKey = UUID.randomUUID().toString())
                } else {
                    response
                }
            }

            val responseMap = correctedResponses.associateBy { it.recordId }
            val operationEntities = buildMap {
                operations.forEach { op ->
                    val linked = responseMap[op.recordId]
                    val normalizedOp = if (linked?.syncStatus == SyncStatus.SYNC_ERROR && op.status == SyncStatus.SYNCED) {
                        op.copy(status = SyncStatus.SYNC_ERROR, errorMessage = LEGACY_SYNC_CORRECTION_MSG)
                    } else {
                        op
                    }
                    put(
                        normalizedOp.recordId,
                        normalizedOp.copy(
                            idempotencyKey = linked?.idempotencyKey?.ifBlank { UUID.randomUUID().toString() }
                                ?: normalizedOp.idempotencyKey.ifBlank { UUID.randomUUID().toString() }
                        ).toEntity()
                    )
                }
                correctedResponses
                    .filter { it.isCompleted && it.syncStatus in setOf(SyncStatus.PENDING_SYNC, SyncStatus.SYNC_ERROR) }
                    .forEach { response ->
                        if (!containsKey(response.recordId)) {
                            put(
                                response.recordId,
                                SyncOperation(
                                    recordId = response.recordId,
                                    idempotencyKey = response.idempotencyKey,
                                    formTitle = response.formTitle,
                                    operationType = "CREATE",
                                    status = response.syncStatus,
                                    errorMessage = response.syncErrorReason
                                ).toEntity()
                            )
                        }
                    }
            }.values.toList()

            database.withTransaction {
                if (correctedResponses.isNotEmpty()) {
                    database.surveyRecordDao().upsertAll(correctedResponses.map { it.toEntity(crypto) })
                }
                if (operationEntities.isNotEmpty()) {
                    database.syncQueueDao().upsertAll(operationEntities)
                }
                if (audits.isNotEmpty()) {
                    database.auditEventDao().insertAll(audits.map { it.toEntity() })
                }
                if (correctedResponses.isNotEmpty()) {
                    database.auditEventDao().insert(
                        AuditEvent(
                            actor = "System Migration",
                            action = "JSON to Room Migration",
                            resource = "Local Database",
                            details = "Migrated ${correctedResponses.size} record(s) and ${operationEntities.size} queue item(s) to Room"
                        ).toEntity()
                    )
                }
            }

            archiveFile(responsesFile)
            archiveFile(operationsFile)
            archiveFile(auditFile)
            prefs.markLegacyJsonMigrated()

            MigrationResult(
                migratedResponses = correctedResponses.size,
                migratedOperations = operationEntities.size,
                migratedAuditEvents = audits.size
            )
        } catch (error: Exception) {
            // Leave original files untouched on parse/migration failure
            MigrationResult(
                error = error.message ?: "Legacy JSON data could not be migrated. Original files were left untouched."
            )
        }
    }

    private fun archiveFile(file: File) {
        if (!file.exists()) return
        val archived = File(file.parentFile, "${file.name}.migrated")
        if (archived.exists()) archived.delete()
        file.renameTo(archived)
    }

    private fun parseResponses(file: File): List<SurveyResponse> {
        val content = file.readText()
        if (content.isBlank()) return emptyList()
        val array = JSONArray(content)
        return buildList {
            for (i in 0 until array.length()) {
                val obj = array.getJSONObject(i)
                add(jsonObjectToResponse(obj))
            }
        }
    }

    private fun parseOperations(file: File): List<SyncOperation> {
        val content = file.readText()
        if (content.isBlank()) return emptyList()
        val array = JSONArray(content)
        return buildList {
            for (i in 0 until array.length()) {
                val obj = array.getJSONObject(i)
                add(
                    SyncOperation(
                        operationId = obj.optString("operationId", UUID.randomUUID().toString()),
                        recordId = obj.getString("recordId"),
                        formTitle = obj.optString("formTitle", "Survey"),
                        operationType = obj.optString("operationType", "CREATE"),
                        timestamp = obj.optLong("timestamp", System.currentTimeMillis()),
                        status = runCatching {
                            SyncStatus.valueOf(obj.optString("status", SyncStatus.PENDING_SYNC.name))
                        }.getOrDefault(SyncStatus.PENDING_SYNC),
                        retryCount = obj.optInt("retryCount", 0),
                        errorMessage = if (obj.has("errorMessage") && !obj.isNull("errorMessage")) {
                            obj.getString("errorMessage")
                        } else null
                    )
                )
            }
        }
    }

    private fun parseAuditEvents(file: File): List<AuditEvent> {
        val content = file.readText()
        if (content.isBlank()) return emptyList()
        val array = JSONArray(content)
        return buildList {
            for (i in 0 until array.length()) {
                val obj = array.getJSONObject(i)
                add(
                    AuditEvent(
                        id = obj.optString("id", UUID.randomUUID().toString()),
                        timestamp = obj.optLong("timestamp", System.currentTimeMillis()),
                        actor = obj.optString("actor", "Field Worker"),
                        action = obj.getString("action"),
                        resource = obj.getString("resource"),
                        details = obj.getString("details")
                    )
                )
            }
        }
    }

    private fun jsonObjectToResponse(obj: JSONObject): SurveyResponse {
        val answersMap = mutableMapOf<String, String>()
        val answersObj = obj.optJSONObject("answers")
        answersObj?.keys()?.forEach { k -> answersMap[k] = answersObj.getString(k) }

        val attachList = mutableListOf<String>()
        val attachArray = obj.optJSONArray("attachments")
        if (attachArray != null) {
            for (i in 0 until attachArray.length()) {
                attachList.add(attachArray.getString(i))
            }
        }

        return SurveyResponse(
            recordId = obj.getString("recordId"),
            formId = obj.getString("formId"),
            formTitle = obj.optString("formTitle", "Survey"),
            formVersion = obj.optInt("formVersion", 1),
            answers = answersMap,
            attachments = attachList,
            syncStatus = runCatching {
                SyncStatus.valueOf(obj.getString("syncStatus"))
            }.getOrDefault(SyncStatus.DRAFT),
            currentSectionIndex = obj.optInt("currentSectionIndex", 0),
            isCompleted = obj.optBoolean("isCompleted", false),
            createdAt = obj.optLong("createdAt", System.currentTimeMillis()),
            updatedAt = obj.optLong("updatedAt", System.currentTimeMillis()),
            clientVersion = obj.optInt("clientVersion", 1),
            serverVersion = obj.optInt("serverVersion", 0),
            syncErrorReason = if (obj.has("syncErrorReason") && !obj.isNull("syncErrorReason")) {
                obj.getString("syncErrorReason")
            } else null,
            createdByWorker = obj.optString("createdByWorker", "Field worker")
        )
    }

    companion object {
        const val LEGACY_SYNC_CORRECTION_MSG =
            "An earlier app version marked this record synced without a server. It remains saved on this device."
    }
}
