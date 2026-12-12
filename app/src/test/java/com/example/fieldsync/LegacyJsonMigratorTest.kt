package com.example.fieldsync

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.fieldsync.data.local.db.FieldSyncDatabase
import com.example.fieldsync.data.local.db.LegacyJsonMigrator
import com.example.fieldsync.data.models.SyncStatus
import com.example.fieldsync.data.security.JvmAesGcmCryptoProvider
import com.example.fieldsync.data.security.SecurePreferences
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class LegacyJsonMigratorTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private lateinit var context: Context
    private lateinit var db: FieldSyncDatabase
    private lateinit var crypto: JvmAesGcmCryptoProvider
    private lateinit var prefs: SecurePreferences

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        crypto = JvmAesGcmCryptoProvider()
        prefs = SecurePreferences(context, crypto)
        db = Room.inMemoryDatabaseBuilder(context, FieldSyncDatabase::class.java)
            .allowMainThreadQueries()
            .build()
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun migratesLegacyJsonSafelyAndReopensUnverifiedSyncedRecords() = runTest {
        val dir = tempFolder.newFolder("fieldsync_data")
        File(dir, "responses.json").writeText(
            """
            [
              {
                "recordId": "legacy-1",
                "formId": "form_crop_inspection",
                "formTitle": "Crop health check",
                "formVersion": 1,
                "syncStatus": "SYNCED",
                "currentSectionIndex": 2,
                "isCompleted": true,
                "createdAt": 1000,
                "updatedAt": 2000,
                "clientVersion": 2,
                "serverVersion": 0,
                "answers": {"f_plot_name": "South Plot"},
                "attachments": []
              }
            ]
            """.trimIndent()
        )
        File(dir, "sync_queue.json").writeText("[]")
        File(dir, "audit_log.json").writeText("[]")

        val migrator = LegacyJsonMigrator(dir, db, crypto, prefs)
        val result = migrator.migrateIfNeeded()

        assertEquals(null, result.error)
        assertEquals(1, result.migratedResponses)
        assertEquals(1, result.migratedOperations)

        val record = db.surveyRecordDao().getById("legacy-1")
        assertNotNull(record)
        assertEquals(SyncStatus.SYNC_ERROR.name, record!!.syncStatus)
        assertTrue(record.encryptedAnswersJson.startsWith("enc:v1:"))
        assertTrue(File(dir, "responses.json.migrated").exists())
        assertFalse(File(dir, "responses.json").exists())
    }

    @Test
    fun corruptedLegacyJsonLeavesOriginalFileUntouchedAndReportsError() = runTest {
        val dir = tempFolder.newFolder("fieldsync_bad")
        val responsesFile = File(dir, "responses.json")
        responsesFile.writeText("{not-valid-json")

        val migrator = LegacyJsonMigrator(dir, db, crypto, prefs)
        val result = migrator.migrateIfNeeded()

        assertNotNull(result.error)
        assertTrue(responsesFile.exists())
        assertFalse(prefs.isLegacyJsonMigrated())
    }
}
