package com.example.fieldsync

import com.example.fieldsync.data.export.ExportFormatter
import com.example.fieldsync.data.models.FieldType
import com.example.fieldsync.data.models.FormField
import com.example.fieldsync.data.models.FormSection
import com.example.fieldsync.data.models.SurveyForm
import com.example.fieldsync.data.models.SurveyResponse
import com.example.fieldsync.data.models.SyncStatus
import com.example.fieldsync.data.security.InputSanitizer
import com.example.fieldsync.data.security.JvmAesGcmCryptoProvider
import com.example.fieldsync.data.security.PinHasher
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class SecurityAndExportTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun aesGcmEncryptDecryptRoundTripHidesPlaintext() {
        val crypto = JvmAesGcmCryptoProvider()
        val secret = """{"f_plot_name":"Secret Sector 9","f_notes":"Sensitive observation"}"""

        val encrypted = crypto.encrypt(secret)
        assertTrue(encrypted.startsWith("enc:v1:"))
        assertFalse(encrypted.contains("Secret Sector 9"))

        val encryptedSecond = crypto.encrypt(secret)
        assertNotEquals(encrypted, encryptedSecond) // Random IV per write

        assertEquals(secret, crypto.decrypt(encrypted))
        assertEquals(secret, crypto.decrypt(encryptedSecond))
    }

    @Test
    fun pinHasherUsesRandomSaltAndVerifiesCorrectly() {
        val hash1 = PinHasher.hashPin("4829")
        val hash2 = PinHasher.hashPin("4829")

        assertNotEquals(hash1, hash2)
        assertTrue(PinHasher.verifyPin("4829", hash1))
        assertFalse(PinHasher.verifyPin("0000", hash1))
    }

    @Test
    fun urlValidationEnforcesHttpsInReleaseAndBlocksEmbeddedCredentials() {
        assertTrue(InputSanitizer.validateServerUrl("https://sync.example.org/").isSuccess)
        assertEquals("https://sync.example.org", InputSanitizer.validateServerUrl("https://sync.example.org/").getOrNull())
        assertTrue(InputSanitizer.validateServerUrl("http://sync.example.org", allowDebugCleartext = false).isFailure)
        assertTrue(InputSanitizer.validateServerUrl("https://user:pass@sync.example.org").isFailure)
        assertTrue(InputSanitizer.validateServerUrl("http://localhost:8080", allowDebugCleartext = true).isSuccess)
    }

    @Test
    fun pathTraversalCheckBlocksEscapingAttachmentsDir() {
        val root = tempFolder.newFolder("attachments")
        val safeFile = File(root, "photo_1.jpg")
        val escapedFile = File(root, "../secrets.txt")

        assertTrue(InputSanitizer.isSafeAttachmentPath(safeFile, root))
        assertFalse(InputSanitizer.isSafeAttachmentPath(escapedFile, root))
        assertEquals("passwd", InputSanitizer.sanitizeFileName("../../etc/passwd"))
    }

    @Test
    fun exportFormatterProducesRfc4180CsvWithFormulaNeutralizationAndValidJson() {
        val form = SurveyForm(
            id = "f1",
            title = "Inspection",
            category = "Ops",
            description = "",
            sections = listOf(
                FormSection(
                    id = "s1",
                    title = "S1",
                    fields = listOf(
                        FormField(id = "f_site", label = "Site", type = FieldType.TEXT),
                        FormField(id = "f_formula", label = "Note", type = FieldType.TEXT)
                    )
                )
            )
        )
        val record = SurveyResponse(
            recordId = "rec-1",
            formId = "f1",
            formTitle = "Inspection",
            answers = mapOf("f_site" to "Plot, \"North\"", "f_formula" to "=cmd|'/C calc'!A0"),
            syncStatus = SyncStatus.PENDING_SYNC,
            isCompleted = true,
            idempotencyKey = "idem-1"
        )

        val csv = ExportFormatter.toCsv(listOf(record), listOf(form))
        assertTrue(csv.contains("\"Plot, \"\"North\"\"\""))
        assertTrue(csv.contains("'=cmd|'/C calc'!A0"))

        val json = ExportFormatter.toJson(listOf(record), listOf(form))
        val parsed = JSONObject(json)
        assertEquals(1, parsed.getInt("recordCount"))
        assertEquals("rec-1", parsed.getJSONArray("records").getJSONObject(0).getString("recordId"))
    }
}
