package com.example.fieldsync

import android.app.Application
import android.graphics.Bitmap
import android.os.Looper
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.fieldsync.data.local.db.FieldSyncDatabase
import com.example.fieldsync.data.models.ConflictResolutionPolicy
import com.example.fieldsync.data.models.ExportFormat
import com.example.fieldsync.data.models.FieldType
import com.example.fieldsync.data.models.FormField
import com.example.fieldsync.data.models.FormSection
import com.example.fieldsync.data.models.SurveyForm
import com.example.fieldsync.data.models.SyncStatus
import com.example.fieldsync.data.security.JvmAesGcmCryptoProvider
import com.example.fieldsync.data.sync.NetworkState
import com.example.fieldsync.data.sync.NetworkStatusProvider
import com.example.fieldsync.viewmodel.FieldSyncViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config

private class StaticNetworkProvider : NetworkStatusProvider {
    override val networkState: StateFlow<NetworkState> = MutableStateFlow(NetworkState(false, false, "Offline"))
    override val isOnline: StateFlow<Boolean> = MutableStateFlow(false)
    override fun close() = Unit
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class FieldSyncViewModelTest {

    private lateinit var app: Application
    private lateinit var container: AppContainer
    private lateinit var viewModel: FieldSyncViewModel

    @Before
    fun setUp() {
        app = ApplicationProvider.getApplicationContext()
        val db = Room.inMemoryDatabaseBuilder(app, FieldSyncDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        container = AppContainer(
            context = app,
            cryptoProvider = JvmAesGcmCryptoProvider(),
            database = db,
            ioDispatcher = Dispatchers.IO,
            enableWorkScheduling = false,
            networkMonitor = StaticNetworkProvider()
        )
        viewModel = FieldSyncViewModel(app, container, enableTts = false)
    }

    @After
    fun tearDown() {
        container.syncEngine.close()
        container.database.close()
        container.mediaStorage.clearAllAttachments()
    }

    private fun awaitCondition(timeoutMs: Long = 5_000, condition: () -> Boolean) {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (!condition() && System.currentTimeMillis() < deadline) {
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            Thread.sleep(25)
        }
        Shadows.shadowOf(Looper.getMainLooper()).idle()
        assertTrue("Condition was not satisfied within ${timeoutMs}ms", condition())
    }

    @Test
    fun surveyLifecycleValidationDraftResumeSubmitAndExport() = runBlocking {
        awaitCondition { viewModel.forms.value.isNotEmpty() }

        val form = viewModel.forms.value.first { it.id == "form_crop_inspection" }
        viewModel.startNewSurvey(form)
        assertNotNull(viewModel.activeResponse.value)

        // Missing required fields blocks submission
        val validationError = viewModel.submitActiveSurvey()
        assertNotNull(validationError)

        // Fill required answers and save draft
        viewModel.updateFieldValue("f_plot_name", "West Ridge")
        viewModel.updateFieldValue("f_crop_type", "Wheat")
        viewModel.updateFieldValue("f_health_rating", "5")
        val sigBmp = Bitmap.createBitmap(100, 50, Bitmap.Config.ARGB_8888)
        viewModel.attachSignatureBitmap("f_sig_extra", sigBmp)
        awaitCondition { viewModel.activeResponse.value?.attachmentItems?.isNotEmpty() == true }

        var savedDone = false
        viewModel.saveDraftAndExit { savedDone = true }
        awaitCondition { savedDone }
        assertNull(viewModel.activeResponse.value)

        awaitCondition { viewModel.responses.value.any { !it.isCompleted } }
        val drafts = viewModel.responses.value.filter { !it.isCompleted }
        assertEquals(1, drafts.size)

        // Resume and submit
        viewModel.resumeDraft(drafts.first())
        var submitCallback = false
        val submitError = viewModel.submitActiveSurvey { submitCallback = true }
        assertNull(submitError)
        awaitCondition { submitCallback }

        awaitCondition { viewModel.responses.value.any { it.isCompleted } }
        val submitted = viewModel.responses.value.filter { it.isCompleted }
        assertEquals(1, submitted.size)
        assertEquals(SyncStatus.PENDING_SYNC, submitted.first().syncStatus)

        val csv = viewModel.formatExport(submitted, ExportFormat.CSV)
        assertTrue(csv.contains("West Ridge"))
        val json = viewModel.formatExport(submitted, ExportFormat.JSON)
        assertTrue(json.contains("West Ridge"))
    }

    @Test
    fun formBuilderSavesCustomFormAndUrlValidationRejectsCleartextInReleaseMode() = runBlocking {
        awaitCondition { viewModel.forms.value.isNotEmpty() }

        val custom = SurveyForm(
            id = "",
            title = "Water Quality Test",
            category = "Hydrology",
            description = "Check pH and turbidity",
            sections = listOf(
                FormSection(
                    id = "s1",
                    title = "Readings",
                    fields = listOf(
                        FormField(id = "ph", label = "pH Level", type = FieldType.NUMBER, isRequired = true, minValue = 0.0, maxValue = 14.0)
                    )
                )
            )
        )
        var savedForm: SurveyForm? = null
        viewModel.saveCustomForm(custom) { res -> savedForm = res.getOrNull() }
        awaitCondition { savedForm != null }
        awaitCondition { viewModel.forms.value.any { it.title == "Water Quality Test" } }

        val badConfig = viewModel.saveBackendConfiguration(
            rawUrl = "http://user:pass@example.org",
            authToken = "tok",
            autoSyncEnabled = true,
            wifiOnlySync = false,
            conflictPolicy = ConflictResolutionPolicy.MANUAL
        )
        assertTrue(badConfig.isFailure)

        val okConfig = viewModel.saveBackendConfiguration(
            rawUrl = "https://sync.example.org",
            authToken = "tok-123",
            autoSyncEnabled = true,
            wifiOnlySync = true,
            conflictPolicy = ConflictResolutionPolicy.CLIENT_WINS
        )
        assertTrue(okConfig.isSuccess)
        assertTrue(viewModel.syncConfig.value.isConfigured)
        assertTrue(viewModel.syncConfig.value.hasAuthToken)
    }
}
