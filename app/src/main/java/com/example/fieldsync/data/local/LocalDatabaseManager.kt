package com.example.fieldsync.data.local

import android.content.Context
import android.content.SharedPreferences
import android.util.AtomicFile
import com.example.fieldsync.data.models.AuditEvent
import com.example.fieldsync.data.models.SyncOperation
import com.example.fieldsync.data.models.SyncStatus
import com.example.fieldsync.data.models.SurveyResponse
import com.example.fieldsync.data.models.UserRole
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID

/** Stores survey responses and the sync queue in the app's private files. */
class LocalDatabaseManager(private val context: Context) {

    private val prefs: SharedPreferences = context.getSharedPreferences("fieldsync_db_prefs", Context.MODE_PRIVATE)
    private val storageDir: File = File(context.filesDir, "fieldsync_data").apply {
        if (!exists() && !mkdirs()) error("Unable to create FieldSync storage")
    }
    private val attachmentsDir: File = File(context.filesDir, "attachments").apply {
        if (!exists() && !mkdirs()) error("Unable to create FieldSync attachments storage")
    }

    private val responsesFile = File(storageDir, "responses.json")
    private val operationsFile = File(storageDir, "sync_queue.json")
    private val auditFile = File(storageDir, "audit_log.json")
    var initializationError: String? = null
        private set

    init {
        try {
            if (!responsesFile.exists()) saveResponsesToDisk(emptyList())
            if (!operationsFile.exists()) saveOperationsToDisk(emptyList())
            if (!auditFile.exists()) saveAuditEventsToDisk(emptyList())
            correctPreviousSimulatedSyncResults()
            reconcilePendingSubmissions()
        } catch (error: Exception) {
            initializationError = error.message ?: "Local FieldSync data could not be initialized."
        }
    }

    fun clearInitializationError() {
        initializationError = null
    }

    @Synchronized
    private fun correctPreviousSimulatedSyncResults() {
        val oldSuccesses = getAllResponses().filter { it.isCompleted && it.syncStatus == SyncStatus.SYNCED }
        if (oldSuccesses.isEmpty()) return

        val affectedIds = oldSuccesses.mapTo(mutableSetOf()) { it.recordId }
        val message = "An earlier app version marked this record synced without a server. It remains saved on this device."
        val operations = getAllSyncOperations().toMutableList()
        oldSuccesses.forEach { response ->
            val index = operations.indexOfFirst { it.recordId == response.recordId }
            if (index >= 0) {
                operations[index] = operations[index].copy(
                    status = SyncStatus.SYNC_ERROR,
                    errorMessage = message
                )
            } else {
                operations += SyncOperation(
                    recordId = response.recordId,
                    formTitle = response.formTitle,
                    operationType = "CREATE",
                    status = SyncStatus.SYNC_ERROR,
                    errorMessage = message
                )
            }
        }
        saveOperationsToDisk(operations)
        val responses = getAllResponses().map { response ->
            if (response.recordId in affectedIds) {
                response.copy(syncStatus = SyncStatus.SYNC_ERROR, syncErrorReason = message, serverVersion = 0)
            } else response
        }
        saveResponsesToDisk(responses)
        addAuditEvent("Sync Status Corrected", "Local Records", "Reopened ${oldSuccesses.size} record(s) from a previous simulated sync")
    }

    @Synchronized
    private fun reconcilePendingSubmissions() {
        val queuedIds = getAllSyncOperations().mapTo(mutableSetOf()) { it.recordId }
        getAllResponses()
            .filter { it.isCompleted && it.syncStatus in setOf(SyncStatus.PENDING_SYNC, SyncStatus.SYNC_ERROR) }
            .filterNot { it.recordId in queuedIds }
            .forEach { response ->
                queueSyncOperation(response.recordId, response.formTitle, "CREATE")
            }
    }

    // --- Role & Settings Preferences ---

    fun getUserRole(): UserRole {
        val name = prefs.getString("user_role", UserRole.FIELD_WORKER.name) ?: UserRole.FIELD_WORKER.name
        return try { UserRole.valueOf(name) } catch (e: Exception) { UserRole.FIELD_WORKER }
    }

    fun setUserRole(role: UserRole) {
        prefs.edit().putString("user_role", role.name).apply()
        addAuditEvent("Role Switch", "System Role", "User changed role to ${role.displayName}")
    }

    fun isLargeTextMode(): Boolean {
        return prefs.getBoolean("large_text_mode", true)
    }

    fun setLargeTextMode(enabled: Boolean) {
        prefs.edit().putBoolean("large_text_mode", enabled).apply()
    }

    fun isVoicePromptsEnabled(): Boolean {
        return prefs.getBoolean("voice_prompts_enabled", true)
    }

    fun setVoicePromptsEnabled(enabled: Boolean) {
        prefs.edit().putBoolean("voice_prompts_enabled", enabled).apply()
    }

    // --- Survey Responses Persistence ---

    @Synchronized
    fun getAllResponses(): List<SurveyResponse> {
        return try {
            val content = responsesFile.readText()
            if (content.isBlank()) return emptyList()
            val jsonArray = JSONArray(content)
            val list = mutableListOf<SurveyResponse>()
            for (i in 0 until jsonArray.length()) {
                val obj = jsonArray.getJSONObject(i)
                list.add(jsonObjectToResponse(obj))
            }
            list.sortedByDescending { it.updatedAt }
        } catch (e: Exception) {
            throw IllegalStateException("Survey data could not be read. The original file was left untouched.", e)
        }
    }

    @Synchronized
    fun getResponseById(recordId: String): SurveyResponse? {
        return getAllResponses().find { it.recordId == recordId }
    }

    @Synchronized
    fun saveResponse(response: SurveyResponse): SurveyResponse {
        val currentList = getAllResponses().toMutableList()
        val index = currentList.indexOfFirst { it.recordId == response.recordId }
        
        val updatedResponse = response.copy(
            updatedAt = System.currentTimeMillis(),
            clientVersion = response.clientVersion + 1
        )

        if (index >= 0) {
            currentList[index] = updatedResponse
        } else {
            currentList.add(updatedResponse)
        }

        saveResponsesToDisk(currentList)

        // Queue sync operation if submitted (or update queue)
        if (updatedResponse.isCompleted && updatedResponse.syncStatus == SyncStatus.PENDING_SYNC) {
            queueSyncOperation(
                recordId = updatedResponse.recordId,
                formTitle = updatedResponse.formTitle,
                opType = if (index >= 0) "UPDATE" else "CREATE"
            )
        }

        addAuditEvent(
            action = if (updatedResponse.isCompleted) "Survey Submitted" else "Draft Saved",
            resource = updatedResponse.formTitle,
            details = "Record ID: ${updatedResponse.recordId}, Status: ${updatedResponse.syncStatus}"
        )

        return updatedResponse
    }

    @Synchronized
    fun updateResponseSyncStatus(recordId: String, status: SyncStatus, errorMessage: String? = null) {
        val currentList = getAllResponses().toMutableList()
        val index = currentList.indexOfFirst { it.recordId == recordId }
        if (index >= 0) {
            val item = currentList[index]
            val updated = item.copy(
                syncStatus = status,
                syncErrorReason = errorMessage,
                serverVersion = if (status == SyncStatus.SYNCED) item.clientVersion else item.serverVersion,
                updatedAt = System.currentTimeMillis()
            )
            currentList[index] = updated
            saveResponsesToDisk(currentList)
        }
    }

    @Synchronized
    fun deleteResponse(recordId: String): Boolean {
        val currentList = getAllResponses()
        val response = currentList.firstOrNull { it.recordId == recordId } ?: return false
        if (response.isCompleted) return false

        val remainingResponses = currentList.filterNot { it.recordId == recordId }
        saveResponsesToDisk(remainingResponses)
        val ops = getAllSyncOperations().filterNot { it.recordId == recordId }
        saveOperationsToDisk(ops)
        addAuditEvent("Record Discarded", "Survey Record", "Deleted record $recordId")
        return true
    }

    private fun saveResponsesToDisk(responses: List<SurveyResponse>) {
        val jsonArray = JSONArray()
        responses.forEach { jsonArray.put(responseToJsonObject(it)) }
        writeAtomically(responsesFile, jsonArray.toString(2))
    }

    // --- Sync Queue Persistence ---

    @Synchronized
    fun getAllSyncOperations(): List<SyncOperation> {
        return try {
            val content = operationsFile.readText()
            if (content.isBlank()) return emptyList()
            val jsonArray = JSONArray(content)
            val list = mutableListOf<SyncOperation>()
            for (i in 0 until jsonArray.length()) {
                val obj = jsonArray.getJSONObject(i)
                list.add(
                    SyncOperation(
                        operationId = obj.optString("operationId", UUID.randomUUID().toString()),
                        recordId = obj.getString("recordId"),
                        formTitle = obj.optString("formTitle", "Survey"),
                        operationType = obj.optString("operationType", "CREATE"),
                        timestamp = obj.optLong("timestamp", System.currentTimeMillis()),
                        status = try { SyncStatus.valueOf(obj.optString("status", SyncStatus.PENDING_SYNC.name)) } catch (e: Exception) { SyncStatus.PENDING_SYNC },
                        retryCount = obj.optInt("retryCount", 0),
                        errorMessage = if (obj.has("errorMessage")) obj.getString("errorMessage") else null
                    )
                )
            }
            list
        } catch (e: Exception) {
            throw IllegalStateException("The sync queue could not be read. The original file was left untouched.", e)
        }
    }

    @Synchronized
    fun queueSyncOperation(recordId: String, formTitle: String, opType: String) {
        val ops = getAllSyncOperations().toMutableList()
        ops.removeAll { it.recordId == recordId } // Keep latest state operation
        ops.add(
            SyncOperation(
                recordId = recordId,
                formTitle = formTitle,
                operationType = opType,
                status = SyncStatus.PENDING_SYNC
            )
        )
        saveOperationsToDisk(ops)
    }

    @Synchronized
    fun saveOperationsToDisk(ops: List<SyncOperation>) {
        val jsonArray = JSONArray()
        ops.forEach { op ->
            val obj = JSONObject().apply {
                put("operationId", op.operationId)
                put("recordId", op.recordId)
                put("formTitle", op.formTitle)
                put("operationType", op.operationType)
                put("timestamp", op.timestamp)
                put("status", op.status.name)
                put("retryCount", op.retryCount)
                if (op.errorMessage != null) put("errorMessage", op.errorMessage)
            }
            jsonArray.put(obj)
        }
        writeAtomically(operationsFile, jsonArray.toString(2))
    }

    // --- Audit Log Persistence ---

    @Synchronized
    fun getAuditEvents(): List<AuditEvent> {
        return try {
            val content = auditFile.readText()
            if (content.isBlank()) return emptyList()
            val jsonArray = JSONArray(content)
            val list = mutableListOf<AuditEvent>()
            for (i in 0 until jsonArray.length()) {
                val obj = jsonArray.getJSONObject(i)
                list.add(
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
            list.sortedByDescending { it.timestamp }
        } catch (e: Exception) {
            throw IllegalStateException("The local audit log could not be read. The original file was left untouched.", e)
        }
    }

    @Synchronized
    fun addAuditEvent(action: String, resource: String, details: String) {
        val events = getAuditEvents().toMutableList()
        val event = AuditEvent(
            actor = getUserRole().displayName,
            action = action,
            resource = resource,
            details = details
        )
        events.add(0, event)
        saveAuditEventsToDisk(events.take(100)) // Keep last 100 events
    }

    private fun saveAuditEventsToDisk(events: List<AuditEvent>) {
        val jsonArray = JSONArray()
        events.forEach { ev ->
            val obj = JSONObject().apply {
                put("id", ev.id)
                put("timestamp", ev.timestamp)
                put("actor", ev.actor)
                put("action", ev.action)
                put("resource", ev.resource)
                put("details", ev.details)
            }
            jsonArray.put(obj)
        }
        writeAtomically(auditFile, jsonArray.toString(2))
    }

    private fun writeAtomically(file: File, contents: String) {
        val atomicFile = AtomicFile(file)
        val stream = atomicFile.startWrite()
        try {
            stream.write(contents.toByteArray(Charsets.UTF_8))
            atomicFile.finishWrite(stream)
        } catch (error: Exception) {
            atomicFile.failWrite(stream)
            throw IllegalStateException("Local data could not be saved. Please keep FieldSync open and try again.", error)
        }
    }

    // --- Reset Storage ---

    @Synchronized
    fun clearAllData() {
        saveResponsesToDisk(emptyList())
        saveOperationsToDisk(emptyList())
        saveAuditEventsToDisk(emptyList())
        attachmentsDir.listFiles()?.forEach { it.delete() }
        addAuditEvent("System Storage Reset", "Database", "All local field data cleared")
    }

    // --- JSON Converters ---

    private fun responseToJsonObject(res: SurveyResponse): JSONObject {
        return JSONObject().apply {
            put("recordId", res.recordId)
            put("formId", res.formId)
            put("formTitle", res.formTitle)
            put("formVersion", res.formVersion)
            put("syncStatus", res.syncStatus.name)
            put("currentSectionIndex", res.currentSectionIndex)
            put("isCompleted", res.isCompleted)
            put("createdAt", res.createdAt)
            put("updatedAt", res.updatedAt)
            put("clientVersion", res.clientVersion)
            put("serverVersion", res.serverVersion)
            put("createdByWorker", res.createdByWorker)
            if (res.syncErrorReason != null) put("syncErrorReason", res.syncErrorReason)

            val answersObj = JSONObject()
            res.answers.forEach { (k, v) -> answersObj.put(k, v) }
            put("answers", answersObj)

            val attachArray = JSONArray()
            res.attachments.forEach { attachArray.put(it) }
            put("attachments", attachArray)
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
            syncStatus = try { SyncStatus.valueOf(obj.getString("syncStatus")) } catch (e: Exception) { SyncStatus.DRAFT },
            currentSectionIndex = obj.optInt("currentSectionIndex", 0),
            isCompleted = obj.optBoolean("isCompleted", false),
            createdAt = obj.optLong("createdAt", System.currentTimeMillis()),
            updatedAt = obj.optLong("updatedAt", System.currentTimeMillis()),
            clientVersion = obj.optInt("clientVersion", 1),
            serverVersion = obj.optInt("serverVersion", 0),
            syncErrorReason = if (obj.has("syncErrorReason")) obj.getString("syncErrorReason") else null,
            createdByWorker = obj.optString("createdByWorker", "Field worker")
        )
    }
}
