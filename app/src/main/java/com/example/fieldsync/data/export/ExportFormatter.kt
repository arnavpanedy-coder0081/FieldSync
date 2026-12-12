package com.example.fieldsync.data.export

import com.example.fieldsync.data.models.SurveyForm
import com.example.fieldsync.data.models.SurveyResponse
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

object ExportFormatter {

    fun toJson(
        responses: List<SurveyResponse>,
        forms: List<SurveyForm>,
        exportedAtMs: Long = System.currentTimeMillis()
    ): String {
        val formMap = forms.associateBy { it.id }
        val recordsArray = JSONArray()
        responses.forEach { response ->
            val form = formMap[response.formId]
            val fieldLabelMap = form?.sections
                ?.flatMap { it.fields }
                ?.associate { it.id to it.label }
                .orEmpty()

            val answersObj = JSONObject()
            response.answers.toSortedMap().forEach { (fieldId, value) ->
                answersObj.put(
                    fieldId,
                    JSONObject().apply {
                        put("label", fieldLabelMap[fieldId] ?: fieldId)
                        put("value", value)
                    }
                )
            }

            val attachmentsArray = JSONArray()
            response.attachmentItems.forEach { att ->
                attachmentsArray.put(
                    JSONObject().apply {
                        put("attachmentId", att.attachmentId)
                        put("fieldId", att.fieldId)
                        put("type", att.type.name)
                        put("mimeType", att.mimeType)
                        put("sizeBytes", att.sizeBytes)
                        put("sha256Checksum", att.sha256Checksum)
                        put("uploadStatus", att.uploadStatus.name)
                    }
                )
            }

            recordsArray.put(
                JSONObject().apply {
                    put("recordId", response.recordId)
                    put("formId", response.formId)
                    put("formTitle", response.formTitle)
                    put("formVersion", response.formVersion)
                    put("syncStatus", response.syncStatus.name)
                    put("isCompleted", response.isCompleted)
                    put("clientVersion", response.clientVersion)
                    put("serverVersion", response.serverVersion)
                    put("idempotencyKey", response.idempotencyKey)
                    put("createdByWorker", response.createdByWorker)
                    put("createdAtIso", formatIsoUtc(response.createdAt))
                    put("updatedAtIso", formatIsoUtc(response.updatedAt))
                    put("answers", answersObj)
                    put("attachments", attachmentsArray)
                }
            )
        }

        return JSONObject().apply {
            put("schemaVersion", 1)
            put("exportedAtIso", formatIsoUtc(exportedAtMs))
            put("recordCount", responses.size)
            put("records", recordsArray)
        }.toString(2)
    }

    fun toCsv(
        responses: List<SurveyResponse>,
        forms: List<SurveyForm>
    ): String {
        val formMap = forms.associateBy { it.id }
        val answerKeys = linkedSetOf<String>()
        responses.forEach { response ->
            answerKeys.addAll(response.answers.keys.sorted())
        }

        val header = buildList {
            add("record_id")
            add("form_id")
            add("form_title")
            add("form_version")
            add("sync_status")
            add("client_version")
            add("server_version")
            add("created_by")
            add("updated_at_iso")
            add("attachment_count")
            answerKeys.forEach { key ->
                val label = formMap.values
                    .asSequence()
                    .flatMap { it.sections.asSequence() }
                    .flatMap { it.fields.asSequence() }
                    .firstOrNull { it.id == key }
                    ?.label
                add(if (label != null) "$label ($key)" else key)
            }
        }

        val sb = StringBuilder()
        sb.appendLine(header.joinToString(",") { escapeCsvCell(it) })

        responses.forEach { response ->
            val row = buildList {
                add(response.recordId)
                add(response.formId)
                add(response.formTitle)
                add(response.formVersion.toString())
                add(response.syncStatus.name)
                add(response.clientVersion.toString())
                add(response.serverVersion.toString())
                add(response.createdByWorker)
                add(formatIsoUtc(response.updatedAt))
                add(response.attachmentItems.size.coerceAtLeast(response.attachments.size).toString())
                answerKeys.forEach { key ->
                    add(response.answers[key].orEmpty())
                }
            }
            sb.appendLine(row.joinToString(",") { escapeCsvCell(it) })
        }

        return sb.toString()
    }

    /**
     * Escapes RFC-4180 CSV cells and neutralizes spreadsheet formula injection
     * (leading =, +, -, @, tab, CR) when the cell is not a plain signed number.
     */
    fun escapeCsvCell(raw: String): String {
        val trimmed = raw.trimStart()
        val isPlainNumber = raw.toDoubleOrNull() != null
        val safe = if (!isPlainNumber && trimmed.isNotEmpty() && trimmed[0] in charArrayOf('=', '+', '-', '@', '\t', '\r')) {
            "'$raw"
        } else {
            raw
        }
        val needsQuotes = safe.contains(',') || safe.contains('"') || safe.contains('\n') || safe.contains('\r')
        return if (needsQuotes) {
            "\"${safe.replace("\"", "\"\"")}\""
        } else {
            safe
        }
    }

    private fun formatIsoUtc(timestampMs: Long): String {
        val sdf = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US)
        sdf.timeZone = TimeZone.getTimeZone("UTC")
        return sdf.format(Date(timestampMs))
    }
}
