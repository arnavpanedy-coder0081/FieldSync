package com.example.fieldsync.data.local.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
interface FormTemplateDao {
    @Query("SELECT * FROM form_templates ORDER BY isBuiltIn DESC, updatedAt DESC")
    fun observeAll(): Flow<List<FormTemplateEntity>>

    @Query("SELECT * FROM form_templates ORDER BY isBuiltIn DESC, updatedAt DESC")
    suspend fun getAll(): List<FormTemplateEntity>

    @Query("SELECT * FROM form_templates WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): FormTemplateEntity?

    @Query("SELECT COUNT(*) FROM form_templates")
    suspend fun count(): Int

    @Upsert
    suspend fun upsert(entity: FormTemplateEntity)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertAllIgnore(entities: List<FormTemplateEntity>)

    @Query("DELETE FROM form_templates WHERE id = :id AND isBuiltIn = 0")
    suspend fun deleteCustomForm(id: String): Int
}

@Dao
interface SurveyRecordDao {
    @Query("SELECT * FROM survey_records ORDER BY updatedAt DESC")
    fun observeAll(): Flow<List<SurveyRecordEntity>>

    @Query("SELECT * FROM survey_records ORDER BY updatedAt DESC")
    suspend fun getAll(): List<SurveyRecordEntity>

    @Query("SELECT * FROM survey_records WHERE recordId = :recordId LIMIT 1")
    suspend fun getById(recordId: String): SurveyRecordEntity?

    @Upsert
    suspend fun upsert(entity: SurveyRecordEntity)

    @Upsert
    suspend fun upsertAll(entities: List<SurveyRecordEntity>)

    @Query("DELETE FROM survey_records WHERE recordId = :recordId AND isCompleted = 0")
    suspend fun deleteDraftById(recordId: String): Int

    @Query("DELETE FROM survey_records")
    suspend fun deleteAll()
}

@Dao
interface AttachmentDao {
    @Query("SELECT * FROM attachments ORDER BY createdAt DESC")
    fun observeAll(): Flow<List<AttachmentEntity>>

    @Query("SELECT * FROM attachments WHERE recordId = :recordId ORDER BY createdAt ASC")
    suspend fun getForRecord(recordId: String): List<AttachmentEntity>

    @Query("SELECT * FROM attachments WHERE attachmentId = :attachmentId LIMIT 1")
    suspend fun getById(attachmentId: String): AttachmentEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: AttachmentEntity)

    @Query("UPDATE attachments SET uploadStatus = :status, remoteUrl = :remoteUrl WHERE attachmentId = :attachmentId")
    suspend fun updateUploadStatus(attachmentId: String, status: String, remoteUrl: String?)

    @Query("DELETE FROM attachments WHERE attachmentId = :attachmentId")
    suspend fun deleteById(attachmentId: String)

    @Query("DELETE FROM attachments WHERE recordId = :recordId AND fieldId = :fieldId")
    suspend fun deleteByField(recordId: String, fieldId: String)
}

@Dao
interface SyncQueueDao {
    @Query("SELECT * FROM sync_queue ORDER BY timestamp DESC")
    fun observeAll(): Flow<List<SyncQueueEntity>>

    @Query("SELECT * FROM sync_queue ORDER BY timestamp ASC")
    suspend fun getAll(): List<SyncQueueEntity>

    @Query("SELECT * FROM sync_queue WHERE recordId = :recordId LIMIT 1")
    suspend fun getByRecordId(recordId: String): SyncQueueEntity?

    @Query(
        "SELECT * FROM sync_queue WHERE status IN ('PENDING_SYNC', 'SYNC_ERROR', 'SYNCING') " +
            "ORDER BY timestamp ASC"
    )
    suspend fun getActiveQueue(): List<SyncQueueEntity>

    @Upsert
    suspend fun upsert(entity: SyncQueueEntity)

    @Upsert
    suspend fun upsertAll(entities: List<SyncQueueEntity>)

    @Query("DELETE FROM sync_queue WHERE recordId = :recordId")
    suspend fun deleteByRecordId(recordId: String)

    @Query("DELETE FROM sync_queue")
    suspend fun deleteAll()
}

@Dao
interface SubmissionHistoryDao {
    @Query("SELECT * FROM submission_history ORDER BY timestamp DESC LIMIT 200")
    fun observeRecent(): Flow<List<SubmissionHistoryEntity>>

    @Query("SELECT * FROM submission_history WHERE recordId = :recordId ORDER BY timestamp DESC")
    suspend fun getForRecord(recordId: String): List<SubmissionHistoryEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entity: SubmissionHistoryEntity)

    @Query("DELETE FROM submission_history")
    suspend fun deleteAll()
}

@Dao
interface AuditEventDao {
    @Query("SELECT * FROM audit_events ORDER BY timestamp DESC LIMIT 150")
    fun observeRecent(): Flow<List<AuditEventEntity>>

    @Query("SELECT * FROM audit_events ORDER BY timestamp DESC")
    suspend fun getAll(): List<AuditEventEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entity: AuditEventEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(entities: List<AuditEventEntity>)

    @Query("DELETE FROM audit_events")
    suspend fun deleteAll()

    @Transaction
    suspend fun clearOperationalData() {
        // Implemented via FieldSyncDatabase helper when needed
    }
}
