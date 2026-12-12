package com.example.fieldsync.data.repository

import com.example.fieldsync.data.local.SampleData
import com.example.fieldsync.data.local.db.AuditEventEntity
import com.example.fieldsync.data.local.db.EntityMappers.toDomain
import com.example.fieldsync.data.local.db.EntityMappers.toEntity
import com.example.fieldsync.data.local.db.FieldSyncDatabase
import com.example.fieldsync.data.models.SurveyForm
import com.example.fieldsync.data.models.SurveyValidator
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.util.UUID

class FormRepository(
    private val database: FieldSyncDatabase
) {
    private val formDao = database.formTemplateDao()
    private val auditDao = database.auditEventDao()

    fun observeForms(): Flow<List<SurveyForm>> =
        formDao.observeAll().map { entities -> entities.map { it.toDomain() } }

    suspend fun getAllForms(): List<SurveyForm> =
        formDao.getAll().map { it.toDomain() }

    suspend fun getFormById(id: String): SurveyForm? =
        formDao.getById(id)?.toDomain()

    suspend fun ensureBuiltInFormsSeeded() {
        val now = System.currentTimeMillis()
        val builtIns = SampleData.sampleForms.map { form ->
            form.copy(
                isBuiltIn = true,
                createdAt = if (form.createdAt > 0L) form.createdAt else now,
                updatedAt = if (form.updatedAt > 0L) form.updatedAt else now
            ).toEntity()
        }
        // Upsert built-in templates so schema/field upgrades like real SIGNATURE support apply cleanly
        builtIns.forEach { formDao.upsert(it) }
    }

    suspend fun saveCustomForm(form: SurveyForm, actor: String): Result<SurveyForm> {
        val errors = SurveyValidator.validateFormTemplate(form)
        if (errors.isNotEmpty()) {
            return Result.failure(IllegalArgumentException(errors.first()))
        }
        val now = System.currentTimeMillis()
        val existing = formDao.getById(form.id)
        val saved = form.copy(
            id = form.id.ifBlank { "form_custom_${UUID.randomUUID().toString().take(8)}" },
            isBuiltIn = false,
            version = if (existing != null) existing.version + 1 else form.version.coerceAtLeast(1),
            createdAt = existing?.createdAt ?: now,
            updatedAt = now
        )
        formDao.upsert(saved.toEntity())
        auditDao.insert(
            AuditEventEntity(
                id = UUID.randomUUID().toString(),
                timestamp = now,
                actor = actor,
                action = if (existing == null) "Form Created" else "Form Updated",
                resource = saved.title,
                details = "Template ${saved.id} (v${saved.version}, ${saved.sections.size} sections)"
            )
        )
        return Result.success(saved)
    }

    suspend fun deleteCustomForm(formId: String, actor: String): Boolean {
        val existing = formDao.getById(formId) ?: return false
        if (existing.isBuiltIn) return false
        val deleted = formDao.deleteCustomForm(formId) > 0
        if (deleted) {
            auditDao.insert(
                AuditEventEntity(
                    id = UUID.randomUUID().toString(),
                    timestamp = System.currentTimeMillis(),
                    actor = actor,
                    action = "Form Deleted",
                    resource = existing.title,
                    details = "Deleted custom template $formId"
                )
            )
        }
        return deleted
    }
}
