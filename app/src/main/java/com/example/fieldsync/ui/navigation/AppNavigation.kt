package com.example.fieldsync.ui.navigation

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.fieldsync.data.models.SyncStatus
import com.example.fieldsync.ui.screens.DraftsScreen
import com.example.fieldsync.ui.screens.FormBuilderScreen
import com.example.fieldsync.ui.screens.HomeScreen
import com.example.fieldsync.ui.screens.RecordDetailScreen
import com.example.fieldsync.ui.screens.SettingsScreen
import com.example.fieldsync.ui.screens.SubmittedScreen
import com.example.fieldsync.ui.screens.SurveyFormScreen
import com.example.fieldsync.ui.screens.SurveysScreen
import com.example.fieldsync.ui.screens.SyncCenterScreen
import com.example.fieldsync.viewmodel.FieldSyncViewModel

object AppRoutes {
    const val SURVEY_FORM = "survey_form"
    const val FORM_BUILDER = "form_builder"
    const val FORM_BUILDER_ARG = "formId"
    const val FORM_BUILDER_PATTERN = "form_builder?formId={formId}"
    const val RECORD_DETAIL_ARG = "recordId"
    const val RECORD_DETAIL_PATTERN = "record_detail/{recordId}"

    fun formBuilder(formId: String? = null): String =
        if (formId.isNullOrBlank()) FORM_BUILDER else "$FORM_BUILDER?formId=$formId"

    fun recordDetail(recordId: String): String = "record_detail/$recordId"
}

@Composable
fun FieldSyncApp(viewModel: FieldSyncViewModel) {
    val navController = rememberNavController()
    val snackbarHostState = remember { SnackbarHostState() }
    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = navBackStackEntry?.destination?.route

    val userRole by viewModel.userRole.collectAsState()
    val workerName by viewModel.workerName.collectAsState()
    val responses by viewModel.responses.collectAsState()
    val forms by viewModel.forms.collectAsState()
    val syncOperations by viewModel.syncOperations.collectAsState()
    val submissionHistory by viewModel.submissionHistory.collectAsState()
    val auditEvents by viewModel.auditEvents.collectAsState()
    val isLargeText by viewModel.largeTextMode.collectAsState()
    val isVoicePrompts by viewModel.voicePromptsEnabled.collectAsState()
    val themeMode by viewModel.themeMode.collectAsState()
    val syncConfig by viewModel.syncConfig.collectAsState()
    val hasAdminPin by viewModel.hasAdminPin.collectAsState()

    val connectivityState by viewModel.syncEngine.connectivityState.collectAsState()
    val networkState by viewModel.syncEngine.networkState.collectAsState()
    val isSimulatedOffline by viewModel.syncEngine.isSimulatedOffline.collectAsState()
    val lastSyncTimestamp by viewModel.syncEngine.lastSyncTimestamp.collectAsState()
    val lastSyncMessage by viewModel.syncEngine.lastSyncMessage.collectAsState()
    val isSyncing by viewModel.syncEngine.isSyncing.collectAsState()

    val activeForm by viewModel.activeForm.collectAsState()
    val activeResponse by viewModel.activeResponse.collectAsState()
    val currentSectionIndex by viewModel.currentSectionIndex.collectAsState()
    val formSaveMessage by viewModel.formSaveMessage.collectAsState()
    val storageError by viewModel.storageError.collectAsState()

    val drafts = responses.filter { !it.isCompleted }
    val submittedList = responses.filter { it.isCompleted }
    val pendingSyncCount = submittedList.count {
        it.syncStatus == SyncStatus.PENDING_SYNC ||
            it.syncStatus == SyncStatus.SYNC_ERROR ||
            it.syncStatus == SyncStatus.CONFLICT
    }

    val topLevelRoutes = remember { NavScreen.entries.map { it.route }.toSet() }
    val showBottomBar = currentRoute in topLevelRoutes

    fun navigateTopLevel(screen: NavScreen) {
        navController.navigate(screen.route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    LaunchedEffect(formSaveMessage) {
        formSaveMessage?.let { msg ->
            snackbarHostState.showSnackbar(msg)
            viewModel.clearFormMessage()
        }
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        bottomBar = {
            if (showBottomBar) {
                BottomNavBar(
                    currentRoute = currentRoute,
                    draftCount = drafts.size,
                    pendingSyncCount = pendingSyncCount,
                    isLargeText = isLargeText,
                    onNavigate = { screen -> navigateTopLevel(screen) }
                )
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            NavHost(
                navController = navController,
                startDestination = NavScreen.HOME.route
            ) {
                composable(NavScreen.HOME.route) {
                    HomeScreen(
                        userRole = userRole,
                        workerName = workerName,
                        connectivityState = connectivityState,
                        networkLabel = if (isSimulatedOffline) "Simulated Offline" else networkState.transportLabel,
                        isServerConfigured = syncConfig.isConfigured,
                        responses = responses,
                        forms = forms,
                        isLargeText = isLargeText,
                        onStartSurvey = { form ->
                            viewModel.startNewSurvey(form)
                            navController.navigate(AppRoutes.SURVEY_FORM)
                        },
                        onResumeDraft = { draft ->
                            viewModel.resumeDraft(draft)
                            navController.navigate(AppRoutes.SURVEY_FORM)
                        },
                        onNavigateToSurveys = { navigateTopLevel(NavScreen.SURVEYS) },
                        onNavigateToDrafts = { navigateTopLevel(NavScreen.DRAFTS) },
                        onNavigateToSubmitted = { navigateTopLevel(NavScreen.SUBMITTED) },
                        onNavigateToSync = { navigateTopLevel(NavScreen.SYNC) },
                        onOpenRecord = { id -> navController.navigate(AppRoutes.recordDetail(id)) },
                        onSpeakText = { text -> viewModel.speakText(text) }
                    )
                }

                composable(NavScreen.SURVEYS.route) {
                    SurveysScreen(
                        forms = forms,
                        isLargeText = isLargeText,
                        onStartSurvey = { form ->
                            viewModel.startNewSurvey(form)
                            navController.navigate(AppRoutes.SURVEY_FORM)
                        },
                        onCreateForm = { navController.navigate(AppRoutes.formBuilder()) },
                        onEditForm = { form -> navController.navigate(AppRoutes.formBuilder(form.id)) },
                        onDeleteForm = { id -> viewModel.deleteCustomForm(id) },
                        onSpeakText = { text -> viewModel.speakText(text) }
                    )
                }

                composable(NavScreen.DRAFTS.route) {
                    DraftsScreen(
                        drafts = drafts,
                        isLargeText = isLargeText,
                        onResumeDraft = { draft ->
                            viewModel.resumeDraft(draft)
                            navController.navigate(AppRoutes.SURVEY_FORM)
                        },
                        onDeleteDraft = { recordId -> viewModel.deleteResponse(recordId) },
                        onSpeakText = { text -> viewModel.speakText(text) }
                    )
                }

                composable(NavScreen.SUBMITTED.route) {
                    SubmittedScreen(
                        submittedList = submittedList,
                        isLargeText = isLargeText,
                        mediaStorage = viewModel.mediaStorage,
                        onOpenRecord = { id -> navController.navigate(AppRoutes.recordDetail(id)) },
                        onFormatExport = { list, fmt -> viewModel.formatExport(list, fmt) },
                        onShowMessage = { msg -> viewModel.showMessage(msg) },
                        onSpeakText = { text -> viewModel.speakText(text) }
                    )
                }

                composable(NavScreen.SYNC.route) {
                    SyncCenterScreen(
                        connectivityState = connectivityState,
                        networkLabel = if (isSimulatedOffline) "Simulated Offline" else networkState.transportLabel,
                        syncConfig = syncConfig,
                        isSimulatedOffline = isSimulatedOffline,
                        lastSyncTimestamp = lastSyncTimestamp,
                        lastSyncMessage = lastSyncMessage,
                        syncOperations = syncOperations,
                        submissionHistory = submissionHistory,
                        isSyncing = isSyncing,
                        isLargeText = isLargeText,
                        onToggleOfflineMode = { offline -> viewModel.syncEngine.setSimulatedOffline(offline) },
                        onTriggerSync = { viewModel.syncEngine.triggerSync(forceManual = true) },
                        onRetryFailed = { viewModel.syncEngine.retryFailedNow() },
                        onOpenRecord = { id -> navController.navigate(AppRoutes.recordDetail(id)) },
                        onSpeakText = { text -> viewModel.speakText(text) }
                    )
                }

                composable(NavScreen.SETTINGS.route) {
                    SettingsScreen(
                        userRole = userRole,
                        workerName = workerName,
                        themeMode = themeMode,
                        syncConfig = syncConfig,
                        hasAdminPin = hasAdminPin,
                        isLargeText = isLargeText,
                        isVoicePromptsEnabled = isVoicePrompts,
                        auditEvents = auditEvents,
                        onSetRole = { role -> viewModel.setUserRole(role) },
                        onSetWorkerName = { name -> viewModel.setWorkerName(name) },
                        onSetThemeMode = { mode -> viewModel.setThemeMode(mode) },
                        onSaveBackendConfig = { url, token, auto, wifi, policy ->
                            viewModel.saveBackendConfiguration(url, token, auto, wifi, policy)
                        },
                        onClearAuthToken = { viewModel.clearAuthToken() },
                        onTestConnection = { url, token -> viewModel.testBackendConnection(url, token) },
                        onSetAdminPin = { pin -> viewModel.setAdminPin(pin) },
                        onClearAdminPin = { viewModel.clearAdminPin() },
                        onVerifyAdminPin = { pin -> viewModel.verifyAdminPin(pin) },
                        onSetLargeText = { enabled -> viewModel.setLargeTextMode(enabled) },
                        onSetVoicePrompts = { enabled -> viewModel.setVoicePromptsEnabled(enabled) },
                        onResetData = { viewModel.resetAllSystemData() },
                        onSpeakText = { text -> viewModel.speakText(text) }
                    )
                }

                composable(AppRoutes.SURVEY_FORM) {
                    val form = activeForm
                    val response = activeResponse
                    if (form != null && response != null) {
                        SurveyFormScreen(
                            form = form,
                            response = response,
                            currentSectionIndex = currentSectionIndex,
                            isLargeText = isLargeText,
                            mediaStorage = viewModel.mediaStorage,
                            onUpdateAnswer = { fieldId, value -> viewModel.updateFieldValue(fieldId, value) },
                            onAttachCapturedPhoto = { fieldId, file -> viewModel.attachCapturedPhoto(fieldId, file) },
                            onAttachGalleryImage = { fieldId, uri -> viewModel.attachGalleryImage(fieldId, uri) },
                            onAttachAudioRecording = { fieldId, file, dur -> viewModel.attachAudioRecording(fieldId, file, dur) },
                            onAttachSignatureBitmap = { fieldId, bmp -> viewModel.attachSignatureBitmap(fieldId, bmp) },
                            onRemoveAttachment = { att -> viewModel.removeAttachment(att) },
                            onNextSection = { viewModel.goToNextSection() },
                            onPrevSection = { viewModel.goToPreviousSection() },
                            onSaveDraft = {
                                viewModel.saveDraftAndExit {
                                    navController.popBackStack(AppRoutes.SURVEY_FORM, inclusive = true)
                                }
                            },
                            onSubmitSurvey = {
                                viewModel.submitActiveSurvey {
                                    navController.popBackStack(AppRoutes.SURVEY_FORM, inclusive = true)
                                }
                            },
                            onShowMessage = { msg -> viewModel.showMessage(msg) },
                            onSpeakText = { text -> viewModel.speakText(text) }
                        )
                    }
                }

                composable(
                    route = AppRoutes.FORM_BUILDER_PATTERN,
                    arguments = listOf(
                        navArgument(AppRoutes.FORM_BUILDER_ARG) {
                            type = NavType.StringType
                            nullable = true
                            defaultValue = null
                        }
                    )
                ) { entry ->
                    val formId = entry.arguments?.getString(AppRoutes.FORM_BUILDER_ARG)
                    val initialForm = forms.firstOrNull { it.id == formId }
                    FormBuilderScreen(
                        initialForm = initialForm,
                        isLargeText = isLargeText,
                        onSaveForm = { form, cb -> viewModel.saveCustomForm(form, cb) },
                        onCancel = { navController.popBackStack() }
                    )
                }

                composable(
                    route = AppRoutes.RECORD_DETAIL_PATTERN,
                    arguments = listOf(
                        navArgument(AppRoutes.RECORD_DETAIL_ARG) { type = NavType.StringType }
                    )
                ) { entry ->
                    val recordId = entry.arguments?.getString(AppRoutes.RECORD_DETAIL_ARG).orEmpty()
                    val record = responses.firstOrNull { it.recordId == recordId }
                    val form = forms.firstOrNull { it.id == record?.formId }
                    val history = submissionHistory.filter { it.recordId == recordId }
                    RecordDetailScreen(
                        record = record,
                        form = form,
                        history = history,
                        onResolveKeepLocal = { id -> viewModel.resolveConflictKeepLocal(id) },
                        onResolveUseServer = { id -> viewModel.resolveConflictUseServer(id) },
                        onBack = { navController.popBackStack() }
                    )
                }
            }
        }
    }

    storageError?.let { message ->
        AlertDialog(
            onDismissRequest = { viewModel.initializeStorage() },
            title = { Text("Local data needs attention") },
            text = { Text(message) },
            confirmButton = {
                TextButton(onClick = { viewModel.initializeStorage() }) {
                    Text("Try again")
                }
            }
        )
    }
}
