package com.example.fieldsync

import android.content.Context
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import com.example.fieldsync.data.local.db.FieldSyncDatabase
import com.example.fieldsync.data.local.db.SyncQueueEntity
import com.example.fieldsync.data.media.MediaStorageManager
import com.example.fieldsync.data.models.AttachmentItem
import com.example.fieldsync.data.models.AttachmentType
import com.example.fieldsync.data.models.FieldType
import com.example.fieldsync.data.models.FormField
import com.example.fieldsync.data.models.FormSection
import com.example.fieldsync.data.models.SurveyForm
import com.example.fieldsync.data.models.SurveyResponse
import com.example.fieldsync.data.models.SyncStatus
import com.example.fieldsync.data.repository.FormRepository
import com.example.fieldsync.data.repository.SurveyRepository
import com.example.fieldsync.data.security.JvmAesGcmCryptoProvider
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class FieldSyncDatabaseTest {

    private lateinit var context: Context
    private lateinit var db: FieldSyncDatabase
    private lateinit var crypto: JvmAesGcmCryptoProvider
    private lateinit var mediaStorage: MediaStorageManager

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        crypto = JvmAesGcmCryptoProvider()
        mediaStorage = MediaStorageManager(context)
        db = Room.inMemoryDatabaseBuilder(context, FieldSyncDatabase::class.java)
            .allowMainThreadQueries()
            .build()
    }

    @After
    fun tearDown() {
        db.close()
        mediaStorage.clearAllAttachments()
    }

    @Test
    fun repositoryPersistsEncryptedRecordAndCascadesDraftDelete() = runTest {
        val formRepo = FormRepository(db)
        formRepo.ensureBuiltInFormsSeeded()
        assertTrue(formRepo.getAllForms().size >= 3)

        val surveyRepo = SurveyRepository(db, crypto, mediaStorage)
        val draft = surveyRepo.saveDraft(
            SurveyResponse(
                recordId = "rec-draft-1",
                formId = "form_crop_inspection",
                formTitle = "Crop health check",
                answers = mapOf("f_plot_name" to "Encrypted Plot X")
            ),
            actor = "Field Worker"
        )

        val rawRow = db.surveyRecordDao().getById(draft.recordId)!!
        assertTrue(rawRow.encryptedAnswersJson.startsWith("enc:v1:"))
        assertFalse(rawRow.encryptedAnswersJson.contains("Encrypted Plot X"))

        val photoFile = mediaStorage.createPhotoTargetFile().apply { writeText("fake-jpeg-bytes") }
        val attachment = AttachmentItem(
            attachmentId = "att-1",
            recordId = draft.recordId,
            fieldId = "f_photo",
            type = AttachmentType.PHOTO,
            filePath = photoFile.absolutePath,
            mimeType = "image/jpeg",
            sizeBytes = photoFile.length(),
            sha256Checksum = "abc"
        )
        surveyRepo.attachMedia(draft, attachment)
        assertEquals(1, db.attachmentDao().getForRecord(draft.recordId).size)

        assertTrue(surveyRepo.deleteDraft(draft.recordId, "Field Worker"))
        assertEquals(0, db.attachmentDao().getForRecord(draft.recordId).size)
        assertFalse(File(photoFile.absolutePath).exists())
    }

    @Test
    fun syncQueueEnforcesUniqueRecordIdToPreventDuplicates() = runTest {
        val surveyRepo = SurveyRepository(db, crypto, mediaStorage)
        val response = SurveyResponse(
            recordId = "rec-submit-1",
            formId = "form_crop_inspection",
            formTitle = "Crop health check",
            answers = mapOf("f_plot_name" to "Sector 7")
        )
        val first = surveyRepo.submitSurvey(response, "Field Worker")
        val second = surveyRepo.submitSurvey(first.copy(answers = mapOf("f_plot_name" to "Sector 7B")), "Field Worker")

        assertEquals(first.idempotencyKey, second.idempotencyKey)
        val queueRows: List<SyncQueueEntity> = db.syncQueueDao().getAll()
        assertEquals(1, queueRows.size)
        assertEquals(SyncStatus.PENDING_SYNC.name, queueRows.first().status)

        val history = db.submissionHistoryDao().getForRecord(response.recordId)
        assertEquals(2, history.size)
    }

    @Test
    fun customFormBuilderCrudRespectsBuiltInProtection() = runTest {
        val formRepo = FormRepository(db)
        formRepo.ensureBuiltInFormsSeeded()
        assertFalse(formRepo.deleteCustomForm("form_crop_inspection", "Administrator"))

        val custom = SurveyForm(
            id = "",
            title = "Bridge Check",
            category = "Infrastructure",
            description = "Inspect bridge deck",
            sections = listOf(
                FormSection(
                    id = "s1",
                    title = "Deck",
                    fields = listOf(
                        FormField(id = "f1", label = "Span ID", type = FieldType.TEXT, isRequired = true)
                    )
                )
            )
        )
        val saved = formRepo.saveCustomForm(custom, "Administrator").getOrThrow()
        assertNotNull(formRepo.getFormById(saved.id))
        assertTrue(formRepo.deleteCustomForm(saved.id, "Administrator"))
    }

    @Test
    fun migration1To2PreservesExistingRecordsAndCreatesSubmissionHistory() {
        val dbName = "migration_test_${System.currentTimeMillis()}.db"
        val dbFile = context.getDatabasePath(dbName)
        dbFile.parentFile?.mkdirs()

        val helperFactory = FrameworkSQLiteOpenHelperFactory()
        val helper = helperFactory.create(
            SupportSQLiteOpenHelper.Configuration.builder(context)
                .name(dbName)
                .callback(object : SupportSQLiteOpenHelper.Callback(1) {
                    override fun onCreate(db: SupportSQLiteDatabase) {
                        db.execSQL("CREATE TABLE IF NOT EXISTS `form_templates` (`id` TEXT NOT NULL, `title` TEXT NOT NULL, `category` TEXT NOT NULL, `description` TEXT NOT NULL, `version` INTEGER NOT NULL, `estimatedMinutes` INTEGER NOT NULL, `sectionsJson` TEXT NOT NULL, `isBuiltIn` INTEGER NOT NULL, `createdAt` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL, PRIMARY KEY(`id`))")
                        db.execSQL("CREATE INDEX IF NOT EXISTS `index_form_templates_category` ON `form_templates` (`category`)")
                        db.execSQL("CREATE INDEX IF NOT EXISTS `index_form_templates_updatedAt` ON `form_templates` (`updatedAt`)")
                        db.execSQL("CREATE TABLE IF NOT EXISTS `survey_records` (`recordId` TEXT NOT NULL, `formId` TEXT NOT NULL, `formTitle` TEXT NOT NULL, `formVersion` INTEGER NOT NULL, `encryptedAnswersJson` TEXT NOT NULL, `attachmentsJson` TEXT NOT NULL, `syncStatus` TEXT NOT NULL, `currentSectionIndex` INTEGER NOT NULL, `isCompleted` INTEGER NOT NULL, `createdAt` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL, `clientVersion` INTEGER NOT NULL, `serverVersion` INTEGER NOT NULL, `idempotencyKey` TEXT NOT NULL, `syncErrorReason` TEXT, `hasConflict` INTEGER NOT NULL, `encryptedServerPayloadJson` TEXT, `createdByWorker` TEXT NOT NULL, PRIMARY KEY(`recordId`))")
                        db.execSQL("CREATE INDEX IF NOT EXISTS `index_survey_records_formId` ON `survey_records` (`formId`)")
                        db.execSQL("CREATE INDEX IF NOT EXISTS `index_survey_records_syncStatus` ON `survey_records` (`syncStatus`)")
                        db.execSQL("CREATE INDEX IF NOT EXISTS `index_survey_records_isCompleted` ON `survey_records` (`isCompleted`)")
                        db.execSQL("CREATE INDEX IF NOT EXISTS `index_survey_records_updatedAt` ON `survey_records` (`updatedAt`)")
                        db.execSQL("CREATE TABLE IF NOT EXISTS `attachments` (`attachmentId` TEXT NOT NULL, `recordId` TEXT NOT NULL, `fieldId` TEXT NOT NULL, `attachmentType` TEXT NOT NULL, `filePath` TEXT NOT NULL, `mimeType` TEXT NOT NULL, `sizeBytes` INTEGER NOT NULL, `sha256Checksum` TEXT NOT NULL, `durationMs` INTEGER NOT NULL, `uploadStatus` TEXT NOT NULL, `remoteUrl` TEXT, `createdAt` INTEGER NOT NULL, PRIMARY KEY(`attachmentId`), FOREIGN KEY(`recordId`) REFERENCES `survey_records`(`recordId`) ON UPDATE NO ACTION ON DELETE CASCADE )")
                        db.execSQL("CREATE INDEX IF NOT EXISTS `index_attachments_recordId` ON `attachments` (`recordId`)")
                        db.execSQL("CREATE INDEX IF NOT EXISTS `index_attachments_fieldId` ON `attachments` (`fieldId`)")
                        db.execSQL("CREATE TABLE IF NOT EXISTS `sync_queue` (`operationId` TEXT NOT NULL, `recordId` TEXT NOT NULL, `idempotencyKey` TEXT NOT NULL, `formTitle` TEXT NOT NULL, `operationType` TEXT NOT NULL, `payloadHash` TEXT NOT NULL, `timestamp` INTEGER NOT NULL, `status` TEXT NOT NULL, `retryCount` INTEGER NOT NULL, `nextAttemptAt` INTEGER NOT NULL, `lastAttemptAt` INTEGER NOT NULL, `errorMessage` TEXT, PRIMARY KEY(`operationId`))")
                        db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_sync_queue_recordId` ON `sync_queue` (`recordId`)")
                        db.execSQL("CREATE INDEX IF NOT EXISTS `index_sync_queue_status` ON `sync_queue` (`status`)")
                        db.execSQL("CREATE INDEX IF NOT EXISTS `index_sync_queue_nextAttemptAt` ON `sync_queue` (`nextAttemptAt`)")
                        db.execSQL("CREATE TABLE IF NOT EXISTS `audit_events` (`id` TEXT NOT NULL, `timestamp` INTEGER NOT NULL, `actor` TEXT NOT NULL, `action` TEXT NOT NULL, `resource` TEXT NOT NULL, `details` TEXT NOT NULL, PRIMARY KEY(`id`))")
                        db.execSQL("CREATE INDEX IF NOT EXISTS `index_audit_events_timestamp` ON `audit_events` (`timestamp`)")
                        db.execSQL(
                            "INSERT INTO survey_records VALUES ('v1-rec', 'form_crop_inspection', 'Crop health check', 1, '{\"f_plot_name\":\"Legacy V1\"}', '[]', 'PENDING_SYNC', 0, 1, 1000, 2000, 1, 0, 'idem-v1', NULL, 0, NULL, 'Worker')"
                        )
                    }

                    override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
                })
                .build()
        )
        helper.writableDatabase.close()
        helper.close()

        val migratedDb = Room.databaseBuilder(context, FieldSyncDatabase::class.java, dbName)
            .addMigrations(FieldSyncDatabase.MIGRATION_1_2)
            .allowMainThreadQueries()
            .build()
        try {
            val loaded = kotlinx.coroutines.runBlocking {
                migratedDb.surveyRecordDao().getById("v1-rec")
            }
            assertNotNull(loaded)
            assertEquals(0L, loaded!!.lastSyncedAt)
            assertEquals("Crop health check", loaded.formTitle)
        } finally {
            migratedDb.close()
            dbFile.delete()
        }
    }
}
