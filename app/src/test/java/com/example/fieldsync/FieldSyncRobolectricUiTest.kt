package com.example.fieldsync

import android.app.Application
import android.os.Looper
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.fieldsync.data.local.db.FieldSyncDatabase
import com.example.fieldsync.data.security.JvmAesGcmCryptoProvider
import com.example.fieldsync.data.sync.NetworkState
import com.example.fieldsync.data.sync.NetworkStatusProvider
import com.example.fieldsync.ui.navigation.FieldSyncApp
import com.example.fieldsync.ui.theme.FieldSyncTheme
import com.example.fieldsync.viewmodel.FieldSyncViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config

private class UiTestNetworkProvider : NetworkStatusProvider {
    override val networkState: StateFlow<NetworkState> = MutableStateFlow(NetworkState(false, false, "Offline"))
    override val isOnline: StateFlow<Boolean> = MutableStateFlow(false)
    override fun close() = Unit
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class FieldSyncRobolectricUiTest {

    @get:Rule
    val composeRule = createComposeRule()

    private lateinit var container: AppContainer
    private lateinit var viewModel: FieldSyncViewModel

    @Before
    fun setUp() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val db = Room.inMemoryDatabaseBuilder(app, FieldSyncDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        container = AppContainer(
            context = app,
            cryptoProvider = JvmAesGcmCryptoProvider(),
            database = db,
            ioDispatcher = Dispatchers.IO,
            enableWorkScheduling = false,
            networkMonitor = UiTestNetworkProvider()
        )
        viewModel = FieldSyncViewModel(app, container, enableTts = false)
    }

    @After
    fun tearDown() {
        container.syncEngine.close()
        container.database.close()
    }

    @Test
    fun homeNavigationSurveysAndValidationWorkflow() {
        composeRule.setContent {
            FieldSyncTheme {
                FieldSyncApp(viewModel = viewModel)
            }
        }

        composeRule.waitUntil(timeoutMillis = 10_000) {
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            composeRule.onAllNodesWithText("Crop health check").fetchSemanticsNodes().isNotEmpty()
        }

        composeRule.onNodeWithText("Surveys").performClick()
        composeRule.waitUntil(timeoutMillis = 10_000) {
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            composeRule.onAllNodesWithText("Field Surveys").fetchSemanticsNodes().isNotEmpty() &&
                composeRule.onAllNodesWithText("Crop health check").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithText("Field Surveys").assertIsDisplayed()
        composeRule.onNodeWithText("Build Form").assertIsDisplayed()

        // Start a survey and verify required validation blocks advance
        composeRule.onNodeWithText("Crop health check").performClick()
        composeRule.waitUntil(timeoutMillis = 10_000) {
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            composeRule.onAllNodesWithText("1. Plot Identification").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithText("1. Plot Identification").assertIsDisplayed()
        composeRule.onNodeWithText("Next Section").performClick()
        composeRule.onAllNodesWithText("Required: Plot Name or Code").onFirst().assertIsDisplayed()

        // Save Draft returns back to Surveys
        composeRule.onNodeWithText("Save Draft").performClick()
        composeRule.waitUntil(timeoutMillis = 10_000) {
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            composeRule.onAllNodesWithText("Field Surveys").fetchSemanticsNodes().isNotEmpty()
        }

        // Verify Sync and Settings tabs render cleanly
        composeRule.onNodeWithText("Sync").performClick()
        composeRule.waitUntil(timeoutMillis = 10_000) {
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            composeRule.onAllNodesWithText("Sync Center").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithText("Sync Center").assertIsDisplayed()

        composeRule.onNodeWithText("Settings").performClick()
        composeRule.waitUntil(timeoutMillis = 10_000) {
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            composeRule.onAllNodesWithText("Settings & Security").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithText("Settings & Security").assertIsDisplayed()
    }
}
