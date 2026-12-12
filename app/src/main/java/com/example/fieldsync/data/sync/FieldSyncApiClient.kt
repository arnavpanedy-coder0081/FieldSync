package com.example.fieldsync.data.sync

import com.example.fieldsync.data.models.AttachmentItem
import com.example.fieldsync.data.models.SurveyResponse
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.asRequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.util.concurrent.TimeUnit

sealed class ApiSubmissionResult {
    data class Success(val serverVersion: Int, val syncedAt: Long, val httpCode: Int) : ApiSubmissionResult()
    data class Conflict(val serverVersion: Int, val serverPayloadJson: String, val message: String) : ApiSubmissionResult()
    data class AuthError(val httpCode: Int, val message: String) : ApiSubmissionResult()
    data class ValidationError(val httpCode: Int, val message: String) : ApiSubmissionResult()
    data class TransientError(val httpCode: Int?, val message: String) : ApiSubmissionResult()
}

sealed class ApiAttachmentResult {
    data class Success(val remoteUrl: String) : ApiAttachmentResult()
    data class Failure(val httpCode: Int?, val message: String, val isRetryable: Boolean) : ApiAttachmentResult()
}

class FieldSyncApiClient(
    private val httpClient: OkHttpClient = defaultClient()
) {

    fun checkHealth(baseUrl: String, authToken: String): Result<String> {
        val cleanBase = baseUrl.trim().trimEnd('/')
        if (cleanBase.isBlank()) return Result.failure(IllegalStateException("Backend URL is not configured."))
        val request = Request.Builder()
            .url("$cleanBase/api/v1/health")
            .apply {
                if (authToken.isNotBlank()) header("Authorization", "Bearer $authToken")
            }
            .get()
            .build()

        return try {
            httpClient.newCall(request).execute().use { response ->
                val body = response.body?.string().orEmpty()
                if (response.isSuccessful) {
                    val status = runCatching { JSONObject(body).optString("status", "ok") }.getOrDefault("ok")
                    Result.success("Connected ($status, HTTP ${response.code})")
                } else {
                    Result.failure(IllegalStateException("Server returned HTTP ${response.code}"))
                }
            }
        } catch (e: IOException) {
            Result.failure(IllegalStateException("Unable to reach server: ${e.message ?: "network error"}"))
        }
    }

    fun uploadAttachment(
        baseUrl: String,
        authToken: String,
        attachment: AttachmentItem,
        idempotencyKey: String
    ): ApiAttachmentResult {
        val cleanBase = baseUrl.trim().trimEnd('/')
        val file = File(attachment.filePath)
        if (!file.exists()) {
            return ApiAttachmentResult.Failure(null, "Local attachment file is missing", isRetryable = false)
        }

        val body = MultipartBody.Builder()
            .setType(MultipartBody.FORM)
            .addFormDataPart("attachmentId", attachment.attachmentId)
            .addFormDataPart("recordId", attachment.recordId)
            .addFormDataPart("fieldId", attachment.fieldId)
            .addFormDataPart("type", attachment.type.name)
            .addFormDataPart("sha256", attachment.sha256Checksum)
            .addFormDataPart(
                "file",
                file.name,
                file.asRequestBody(attachment.mimeType.toMediaType())
            )
            .build()

        val request = Request.Builder()
            .url("$cleanBase/api/v1/attachments")
            .header("Idempotency-Key", "${idempotencyKey}_${attachment.attachmentId}")
            .header("X-Content-SHA256", attachment.sha256Checksum)
            .apply {
                if (authToken.isNotBlank()) header("Authorization", "Bearer $authToken")
            }
            .post(body)
            .build()

        return try {
            httpClient.newCall(request).execute().use { response ->
                val raw = response.body?.string().orEmpty()
                when {
                    response.isSuccessful -> {
                        val remoteUrl = runCatching {
                            JSONObject(raw).optString("url", "uploaded://${attachment.attachmentId}")
                        }.getOrDefault("uploaded://${attachment.attachmentId}")
                        ApiAttachmentResult.Success(remoteUrl)
                    }
                    response.code == 401 || response.code == 403 ->
                        ApiAttachmentResult.Failure(response.code, "Authentication rejected attachment upload", isRetryable = false)
                    response.code in 400..499 && response.code != 408 && response.code != 429 ->
                        ApiAttachmentResult.Failure(response.code, "Server rejected attachment (HTTP ${response.code})", isRetryable = false)
                    else ->
                        ApiAttachmentResult.Failure(response.code, "Attachment upload failed (HTTP ${response.code})", isRetryable = true)
                }
            }
        } catch (e: IOException) {
            ApiAttachmentResult.Failure(null, "Network error uploading attachment: ${e.message}", isRetryable = true)
        }
    }

    fun submitRecord(
        baseUrl: String,
        authToken: String,
        record: SurveyResponse
    ): ApiSubmissionResult {
        val cleanBase = baseUrl.trim().trimEnd('/')
        val payloadJson = buildSubmissionPayload(record)
        val request = Request.Builder()
            .url("$cleanBase/api/v1/submissions")
            .header("Content-Type", "application/json; charset=utf-8")
            .header("Idempotency-Key", record.idempotencyKey.ifBlank { record.recordId })
            .header("X-Client-Version", record.clientVersion.toString())
            .apply {
                if (authToken.isNotBlank()) header("Authorization", "Bearer $authToken")
            }
            .post(payloadJson.toRequestBody("application/json; charset=utf-8".toMediaType()))
            .build()

        return try {
            httpClient.newCall(request).execute().use { response ->
                val body = response.body?.string().orEmpty()
                when {
                    response.isSuccessful -> {
                        val obj = runCatching { JSONObject(body) }.getOrNull()
                        val serverVer = obj?.optInt("serverVersion", record.clientVersion) ?: record.clientVersion
                        val syncedAt = obj?.optLong("syncedAt", System.currentTimeMillis()) ?: System.currentTimeMillis()
                        ApiSubmissionResult.Success(serverVer, syncedAt, response.code)
                    }
                    response.code == 409 -> {
                        val obj = runCatching { JSONObject(body) }.getOrNull()
                        val serverVer = obj?.optInt("serverVersion", record.serverVersion + 1) ?: (record.serverVersion + 1)
                        val serverRecord = obj?.optJSONObject("serverRecord")?.toString() ?: body
                        val msg = obj?.optString("message", "Server has a newer version of this record.")
                            ?: "Version conflict detected."
                        ApiSubmissionResult.Conflict(serverVer, serverRecord, msg)
                    }
                    response.code == 401 || response.code == 403 -> {
                        ApiSubmissionResult.AuthError(
                            response.code,
                            "Authentication failed (HTTP ${response.code}). Check your API token in Settings."
                        )
                    }
                    response.code == 400 || response.code == 422 -> {
                        val msg = runCatching { JSONObject(body).optString("message", "") }.getOrDefault("")
                            .ifBlank { "Server rejected record validation (HTTP ${response.code})." }
                        ApiSubmissionResult.ValidationError(response.code, msg)
                    }
                    else -> {
                        ApiSubmissionResult.TransientError(
                            response.code,
                            "Temporary server error (HTTP ${response.code}). Will retry automatically."
                        )
                    }
                }
            }
        } catch (e: IOException) {
            ApiSubmissionResult.TransientError(
                null,
                "Network error while syncing: ${e.message ?: "connection interrupted"}"
            )
        }
    }

    private fun buildSubmissionPayload(record: SurveyResponse): String {
        val answersObj = JSONObject()
        record.answers.toSortedMap().forEach { (k, v) -> answersObj.put(k, v) }

        val attachmentsArray = JSONArray()
        record.attachmentItems.forEach { att ->
            attachmentsArray.put(
                JSONObject().apply {
                    put("attachmentId", att.attachmentId)
                    put("fieldId", att.fieldId)
                    put("type", att.type.name)
                    put("mimeType", att.mimeType)
                    put("sizeBytes", att.sizeBytes)
                    put("sha256Checksum", att.sha256Checksum)
                    put("remoteUrl", att.remoteUrl ?: JSONObject.NULL)
                }
            )
        }

        return JSONObject().apply {
            put("recordId", record.recordId)
            put("formId", record.formId)
            put("formTitle", record.formTitle)
            put("formVersion", record.formVersion)
            put("idempotencyKey", record.idempotencyKey.ifBlank { record.recordId })
            put("clientVersion", record.clientVersion)
            put("baseServerVersion", record.serverVersion)
            put("createdByWorker", record.createdByWorker)
            put("createdAt", record.createdAt)
            put("updatedAt", record.updatedAt)
            put("answers", answersObj)
            put("attachments", attachmentsArray)
        }.toString()
    }

    companion object {
        fun defaultClient(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .writeTimeout(30, TimeUnit.SECONDS)
            .build()
    }
}
