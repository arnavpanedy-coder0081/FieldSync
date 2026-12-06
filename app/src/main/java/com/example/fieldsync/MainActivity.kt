package com.example.fieldsync

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.example.fieldsync.data.models.ConnectivityState
import com.example.fieldsync.ui.navigation.BottomNavBar
import com.example.fieldsync.ui.navigation.NavScreen
import com.example.fieldsync.ui.screens.DraftsScreen
import com.example.fieldsync.ui.screens.HomeScreen
import com.example.fieldsync.ui.screens.SettingsScreen
import com.example.fieldsync.ui.screens.SubmittedScreen
import com.example.fieldsync.ui.screens.SurveyFormScreen
import com.example.fieldsync.ui.screens.SurveysScreen
import com.example.fieldsync.ui.screens.SyncCenterScreen
import com.example.fieldsync.ui.theme.FieldSyncTheme
import com.example.fieldsync.viewmodel.FieldSyncViewModel

class MainActivity : ComponentActivity() {

    private val viewModel: FieldSyncViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            FieldSyncTheme {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    FieldSyncApp(viewModel = viewModel)
                }
            }
        }
    }
}

@Composable
fun FieldSyncApp(viewModel: FieldSyncViewModel) {
    var currentRoute by remember { mutableStateOf(NavScreen.HOME.route) }
    val snackbarHostState = remember { SnackbarHostState() }

    // State Collection
    val userRole by viewModel.userRole.collectAsState()
    val responses by viewModel.responses.collectAsState()
    val forms by viewModel.forms.collectAsState()
    val syncOperations by viewModel.syncOperations.collectAsState()
    val auditEvents by viewModel.auditEvents.collectAsState()
    val isLargeText by viewModel.largeTextMode.collectAsState()
    val isVoicePrompts by viewModel.voicePromptsEnabled.collectAsState()

    val connectivityState by viewModel.syncEngine.connectivityState.collectAsState()
    val isSimulatedOffline by viewModel.syncEngine.isSimulatedOffline.collectAsState()
    val lastSyncTimestamp by viewModel.syncEngine.lastSyncTimestamp.collectAsState()
    val isSyncing by viewModel.syncEngine.isSyncing.collectAsState()

    val activeForm by viewModel.activeForm.collectAsState()
    val activeResponse by viewModel.activeResponse.collectAsState()
    val currentSectionIndex by viewModel.currentSectionIndex.collectAsState()
    val formSaveMessage by viewModel.formSaveMessage.collectAsState()
    val storageError by viewModel.storageError.collectAsState()

    val drafts = responses.filter { !it.isCompleted }
    val submittedList = responses.filter { it.isCompleted }
    val pendingSyncCount = submittedList.count { it.syncStatus.name == "PENDING_SYNC" || it.syncStatus.name == "SYNC_ERROR" }

    // Handle Snackbar Notification
    LaunchedEffect(formSaveMessage) {
        formSaveMessage?.let { msg ->
            snackbarHostState.showSnackbar(msg)
            viewModel.clearFormMessage()
        }
    }

    // If active survey is opened, render full screen survey wizard
    if (activeForm != null && activeResponse != null) {
        SurveyFormScreen(
            form = activeForm!!,
            response = activeResponse!!,
            currentSectionIndex = currentSectionIndex,
            isLargeText = isLargeText,
            onUpdateAnswer = { fieldId, value -> viewModel.updateFieldValue(fieldId, value) },
            onNextSection = { viewModel.goToNextSection() },
            onPrevSection = { viewModel.goToPreviousSection() },
            onSaveDraft = { viewModel.saveDraftAndExit() },
            onSubmitSurvey = { viewModel.submitActiveSurvey() },
            onSpeakText = { text -> viewModel.speakText(text) }
        )
    } else {
        Scaffold(
            snackbarHost = { SnackbarHost(snackbarHostState) },
            bottomBar = {
                BottomNavBar(
                    currentRoute = currentRoute,
                    draftCount = drafts.size,
                    pendingSyncCount = pendingSyncCount,
                    isLargeText = isLargeText,
                    onNavigate = { screen -> currentRoute = screen.route }
                )
            }
        ) { innerPadding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                Crossfade(targetState = currentRoute, label = "ScreenTransition") { route ->
                    when (route) {
                        NavScreen.HOME.route -> HomeScreen(
                            userRole = userRole,
                            connectivityState = connectivityState,
                            responses = responses,
                            forms = forms,
                            isLargeText = isLargeText,
                            onStartSurvey = { form -> viewModel.startNewSurvey(form) },
                            onResumeDraft = { draft -> viewModel.resumeDraft(draft) },
                            onNavigateToSurveys = { currentRoute = NavScreen.SURVEYS.route },
                            onNavigateToDrafts = { currentRoute = NavScreen.DRAFTS.route },
                            onNavigateToSync = { currentRoute = NavScreen.SYNC.route },
                            onSpeakText = { text -> viewModel.speakText(text) }
                        )

                        NavScreen.SURVEYS.route -> SurveysScreen(
                            forms = forms,
                            isLargeText = isLargeText,
                            onStartSurvey = { form -> viewModel.startNewSurvey(form) },
                            onSpeakText = { text -> viewModel.speakText(text) }
                        )

                        NavScreen.DRAFTS.route -> DraftsScreen(
                            drafts = drafts,
                            isLargeText = isLargeText,
                            onResumeDraft = { draft -> viewModel.resumeDraft(draft) },
                            onDeleteDraft = { recordId -> viewModel.deleteResponse(recordId) },
                            onSpeakText = { text -> viewModel.speakText(text) }
                        )

                        NavScreen.SUBMITTED.route -> SubmittedScreen(
                            submittedList = submittedList,
                            isLargeText = isLargeText,
                            onSpeakText = { text -> viewModel.speakText(text) }
                        )

                        NavScreen.SYNC.route -> SyncCenterScreen(
                            connectivityState = connectivityState,
                            isSimulatedOffline = isSimulatedOffline,
                            lastSyncTimestamp = lastSyncTimestamp,
                            syncOperations = syncOperations,
                            isSyncing = isSyncing,
                            isLargeText = isLargeText,
                            onToggleOfflineMode = { offline -> viewModel.syncEngine.setSimulatedOffline(offline) },
                            onTriggerSync = { viewModel.syncEngine.triggerSync() },
                            onSpeakText = { text -> viewModel.speakText(text) }
                        )

                        NavScreen.SETTINGS.route -> SettingsScreen(
                            userRole = userRole,
                            isLargeText = isLargeText,
                            isVoicePromptsEnabled = isVoicePrompts,
                            auditEvents = auditEvents,
                            onSetRole = { role -> viewModel.setUserRole(role) },
                            onSetLargeText = { enabled -> viewModel.setLargeTextMode(enabled) },
                            onSetVoicePrompts = { enabled -> viewModel.setVoicePromptsEnabled(enabled) },
                            onResetData = { viewModel.resetAllSystemData() },
                            onSpeakText = { text -> viewModel.speakText(text) }
                        )
                    }
                }
            }
        }
    }

    storageError?.let { message ->
        AlertDialog(
            onDismissRequest = { viewModel.refreshAllData() },
            title = { Text("Local data needs attention") },
            text = { Text(message) },
            confirmButton = {
                TextButton(onClick = { viewModel.refreshAllData() }) {
                    Text("Try again")
                }
            }
        )
    }
}
