package com.example.fieldsync.viewmodel

import android.app.Application
import android.graphics.Bitmap
import android.net.Uri
import android.speech.tts.TextToSpeech
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.fieldsync.AppContainer
import com.example.fieldsync.BuildConfig
import com.example.fieldsync.FieldSyncApplication
import com.example.fieldsync.data.export.ExportFormatter
import com.example.fieldsync.data.models.AttachmentItem
import com.example.fieldsync.data.models.AuditEvent
import com.example.fieldsync.data.models.ConflictResolutionPolicy
import com.example.fieldsync.data.models.ExportFormat
import com.example.fieldsync.data.models.SubmissionHistoryItem
import com.example.fieldsync.data.models.SurveyForm
import com.example.fieldsync.data.models.SurveyResponse
import com.example.fieldsync.data.models.SurveyValidator
import com.example.fieldsync.data.models.SyncConfig
import com.example.fieldsync.data.models.SyncOperation
import com.example.fieldsync.data.models.SyncStatus
import com.example.fieldsync.data.models.ThemeMode
import com.example.fieldsync.data.models.UserRole
import com.example.fieldsync.data.security.InputSanitizer
import com.example.fieldsync.data.sync.SyncEngine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale

class FieldSyncViewModel(
    application: Application,
    val container: AppContainer,
    enableTts: Boolean = true
) : AndroidViewModel(application), TextToSpeech.OnInitListener {

    private val prefs = container.preferences
    private val formRepository = container.formRepository
    private val surveyRepository = container.surveyRepository
    private val syncRepository = container.syncRepository
    val mediaStorage = container.mediaStorage
    val syncEngine: SyncEngine = container.syncEngine

    private var tts: TextToSpeech? = if (enableTts) TextToSpeech(application, this) else null
    private var isTtsReady = false
    private var draftSaveJob: Job? = null

    val forms: StateFlow<List<SurveyForm>> = formRepository.observeForms()
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val responses: StateFlow<List<SurveyResponse>> = surveyRepository.observeResponses()
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val syncOperations: StateFlow<List<SyncOperation>> = syncRepository.observeSyncQueue()
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val submissionHistory: StateFlow<List<SubmissionHistoryItem>> = syncRepository.observeSubmissionHistory()
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val auditEvents: StateFlow<List<AuditEvent>> = syncRepository.observeAuditEvents()
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    private val _userRole = MutableStateFlow(prefs.getUserRole())
    val userRole: StateFlow<UserRole> = _userRole

    private val _workerName = MutableStateFlow(prefs.getWorkerName())
    val workerName: StateFlow<String> = _workerName

    private val _largeTextMode = MutableStateFlow(prefs.isLargeTextMode())
    val largeTextMode: StateFlow<Boolean> = _largeTextMode

    private val _voicePromptsEnabled = MutableStateFlow(prefs.isVoicePromptsEnabled())
    val voicePromptsEnabled: StateFlow<Boolean> = _voicePromptsEnabled

    private val _themeMode = MutableStateFlow(prefs.getThemeMode())
    val themeMode: StateFlow<ThemeMode> = _themeMode

    private val _syncConfig = MutableStateFlow(prefs.getSyncConfig())
    val syncConfig: StateFlow<SyncConfig> = _syncConfig

    private val _hasAdminPin = MutableStateFlow(prefs.hasAdminPin())
    val hasAdminPin: StateFlow<Boolean> = _hasAdminPin

    private val _activeForm = MutableStateFlow<SurveyForm?>(null)
    val activeForm: StateFlow<SurveyForm?> = _activeForm

    private val _activeResponse = MutableStateFlow<SurveyResponse?>(null)
    val activeResponse: StateFlow<SurveyResponse?> = _activeResponse

    private val _currentSectionIndex = MutableStateFlow(0)
    val currentSectionIndex: StateFlow<Int> = _currentSectionIndex

    private val _formSaveMessage = MutableStateFlow<String?>(null)
    val formSaveMessage: StateFlow<String?> = _formSaveMessage

    private val _storageError = MutableStateFlow<String?>(null)
    val storageError: StateFlow<String?> = _storageError

    init {
        initializeStorage()
    }

    fun initializeStorage() {
        viewModelScope.launch {
            try {
                formRepository.ensureBuiltInFormsSeeded()
                val migration = container.legacyJsonMigrator.migrateIfNeeded()
                if (migration.error != null) {
                    _storageError.value = migration.error
                } else {
                    _storageError.value = null
                }
                syncEngine.refreshConnectivityState()
            } catch (e: Exception) {
                _storageError.value = e.message ?: "Local FieldSync database could not be initialized."
            }
        }
    }

    override fun onInit(status: Int) {
        if (status == TextToSpeech.SUCCESS) {
            tts?.language = Locale.US
            isTtsReady = true
        }
    }

    fun speakText(text: String) {
        if (_voicePromptsEnabled.value && isTtsReady) {
            tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, "FieldSyncTTS")
        }
    }

    fun stopSpeaking() {
        tts?.stop()
    }

    override fun onCleared() {
        tts?.stop()
        tts?.shutdown()
        super.onCleared()
    }

    fun setUserRole(role: UserRole) {
        prefs.setUserRole(role)
        _userRole.value = role
        viewModelScope.launch {
            syncRepository.addAuditEvent(
                actor = role.displayName,
                action = "Role Switch",
                resource = "System Role",
                details = "Switched active view role to ${role.displayName}"
            )
        }
    }

    fun setWorkerName(name: String) {
        prefs.setWorkerName(name)
        _workerName.value = prefs.getWorkerName()
    }

    fun setLargeTextMode(enabled: Boolean) {
        prefs.setLargeTextMode(enabled)
        _largeTextMode.value = enabled
    }

    fun setVoicePromptsEnabled(enabled: Boolean) {
        prefs.setVoicePromptsEnabled(enabled)
        _voicePromptsEnabled.value = enabled
    }

    fun setThemeMode(mode: ThemeMode) {
        prefs.setThemeMode(mode)
        _themeMode.value = mode
    }

    fun setAdminPin(pin: String): Result<Unit> {
        return runCatching {
            prefs.setAdminPin(pin)
            _hasAdminPin.value = true
            viewModelScope.launch {
                syncRepository.addAuditEvent(
                    actor = _userRole.value.displayName,
                    action = "Security PIN Enabled",
                    resource = "Access Control",
                    details = "Configured local supervisor/admin lock PIN"
                )
            }
        }
    }

    fun clearAdminPin() {
        prefs.clearAdminPin()
        _hasAdminPin.value = false
        viewModelScope.launch {
            syncRepository.addAuditEvent(
                actor = _userRole.value.displayName,
                action = "Security PIN Removed",
                resource = "Access Control",
                details = "Removed local supervisor/admin lock PIN"
            )
        }
    }

    fun verifyAdminPin(pin: String): Boolean = prefs.verifyAdminPin(pin)

    fun saveBackendConfiguration(
        rawUrl: String,
        authToken: String,
        autoSyncEnabled: Boolean,
        wifiOnlySync: Boolean,
        conflictPolicy: ConflictResolutionPolicy
    ): Result<Unit> {
        val validated = InputSanitizer.validateServerUrl(
            rawUrl = rawUrl,
            allowDebugCleartext = BuildConfig.DEBUG
        )
        return validated.map { cleanUrl ->
            prefs.saveBackendUrl(cleanUrl)
            if (authToken.isNotBlank()) {
                prefs.saveAuthToken(authToken)
            } else if (cleanUrl.isBlank()) {
                prefs.saveAuthToken("")
            }
            prefs.setAutoSyncEnabled(autoSyncEnabled)
            prefs.setWifiOnlySync(wifiOnlySync)
            prefs.setConflictPolicy(conflictPolicy)
            _syncConfig.value = prefs.getSyncConfig()
            syncEngine.refreshConnectivityState()
            viewModelScope.launch {
                syncRepository.addAuditEvent(
                    actor = _userRole.value.displayName,
                    action = "Sync Config Updated",
                    resource = "Backend API",
                    details = if (cleanUrl.isBlank()) "Cleared backend server URL" else "Configured backend endpoint ($conflictPolicy)"
                )
            }
            _formSaveMessage.value = if (cleanUrl.isBlank()) {
                "Server configuration cleared. App remains in local offline storage mode."
            } else {
                "Sync server configuration saved securely."
            }
        }
    }

    fun clearAuthToken() {
        prefs.saveAuthToken("")
        _syncConfig.value = prefs.getSyncConfig()
        _formSaveMessage.value = "API token cleared."
    }

    suspend fun testBackendConnection(rawUrl: String, rawToken: String): Result<String> {
        val validated = InputSanitizer.validateServerUrl(rawUrl, allowDebugCleartext = BuildConfig.DEBUG)
        val cleanUrl = validated.getOrElse { return Result.failure(it) }
        val effectiveToken = rawToken.ifBlank { prefs.getAuthToken() }
        return withContext(Dispatchers.IO) {
            syncEngine.testConnection(cleanUrl, effectiveToken)
        }
    }

    // --- Active Survey Navigation & Editing ---

    fun startNewSurvey(form: SurveyForm) {
        _activeForm.value = form
        _currentSectionIndex.value = 0
        _activeResponse.value = SurveyResponse(
            formId = form.id,
            formTitle = form.title,
            formVersion = form.version,
            syncStatus = SyncStatus.DRAFT,
            isCompleted = false,
            createdByWorker = _workerName.value
        )
        speakText("Starting ${form.title}. Section 1 of ${form.sections.size}")
    }

    fun resumeDraft(response: SurveyResponse) {
        val form = forms.value.find { it.id == response.formId } ?: forms.value.firstOrNull() ?: return
        _activeForm.value = form
        _activeResponse.value = response
        _currentSectionIndex.value = response.currentSectionIndex.coerceIn(0, (form.sections.size - 1).coerceAtLeast(0))
        speakText("Resuming draft for ${form.title}")
    }

    fun updateFieldValue(fieldId: String, value: String) {
        val current = _activeResponse.value ?: return
        val sanitized = InputSanitizer.sanitizeText(value)
        val updatedAnswers = current.answers.toMutableMap().apply { put(fieldId, sanitized) }
        val updated = current.copy(
            answers = updatedAnswers,
            updatedAt = System.currentTimeMillis()
        )
        _activeResponse.value = updated

        draftSaveJob?.cancel()
        draftSaveJob = viewModelScope.launch {
            delay(180)
            persistDraft(updated)
        }
    }

    fun attachCapturedPhoto(fieldId: String, file: File) {
        val current = _activeResponse.value ?: return
        viewModelScope.launch {
            runCatching {
                val item = withContext(Dispatchers.IO) {
                    mediaStorage.finalizePhotoFile(file, current.recordId, fieldId)
                }
                val saved = surveyRepository.attachMedia(current, item, replaceExistingForField = true)
                if (_activeResponse.value?.recordId == saved.recordId) {
                    _activeResponse.value = saved
                }
                _formSaveMessage.value = "Photo attached locally."
            }.onFailure { err ->
                _storageError.value = err.message ?: "Failed to attach captured photo."
            }
        }
    }

    fun attachGalleryImage(fieldId: String, uri: Uri) {
        val current = _activeResponse.value ?: return
        viewModelScope.launch {
            runCatching {
                val item = withContext(Dispatchers.IO) {
                    mediaStorage.importImageFromUri(
                        getApplication<Application>().contentResolver,
                        uri,
                        current.recordId,
                        fieldId
                    )
                }
                val saved = surveyRepository.attachMedia(current, item, replaceExistingForField = true)
                if (_activeResponse.value?.recordId == saved.recordId) {
                    _activeResponse.value = saved
                }
                _formSaveMessage.value = "Image attached locally."
            }.onFailure { err ->
                _storageError.value = err.message ?: "Failed to import selected image."
            }
        }
    }

    fun attachAudioRecording(fieldId: String, file: File, durationMs: Long) {
        val current = _activeResponse.value ?: return
        viewModelScope.launch {
            runCatching {
                val item = withContext(Dispatchers.IO) {
                    mediaStorage.finalizeAudioFile(file, current.recordId, fieldId, durationMs)
                }
                val saved = surveyRepository.attachMedia(current, item, replaceExistingForField = true)
                if (_activeResponse.value?.recordId == saved.recordId) {
                    _activeResponse.value = saved
                }
                _formSaveMessage.value = "Voice note saved locally."
            }.onFailure { err ->
                _storageError.value = err.message ?: "Failed to save voice note."
            }
        }
    }

    fun attachSignatureBitmap(fieldId: String, bitmap: Bitmap) {
        val current = _activeResponse.value ?: return
        viewModelScope.launch {
            runCatching {
                val item = withContext(Dispatchers.IO) {
                    mediaStorage.saveSignatureBitmap(bitmap, current.recordId, fieldId)
                }
                val withAnswer = current.copy(
                    answers = current.answers + (fieldId to "SIGNED")
                )
                val saved = surveyRepository.attachMedia(withAnswer, item, replaceExistingForField = true)
                if (_activeResponse.value?.recordId == saved.recordId) {
                    _activeResponse.value = saved
                }
                _formSaveMessage.value = "Signature saved."
            }.onFailure { err ->
                _storageError.value = err.message ?: "Failed to save signature."
            }
        }
    }

    fun removeAttachment(attachment: AttachmentItem) {
        val current = _activeResponse.value ?: return
        viewModelScope.launch {
            val updated = if (attachment.type == com.example.fieldsync.data.models.AttachmentType.SIGNATURE) {
                current.copy(answers = current.answers - attachment.fieldId)
            } else {
                current
            }
            val saved = surveyRepository.removeAttachment(updated, attachment)
            if (_activeResponse.value?.recordId == saved.recordId) {
                _activeResponse.value = saved
            }
        }
    }

    fun goToNextSection(): Boolean {
        val form = _activeForm.value ?: return false
        val currentIdx = _currentSectionIndex.value
        if (currentIdx < form.sections.size - 1) {
            val newIdx = currentIdx + 1
            _currentSectionIndex.value = newIdx
            _activeResponse.value?.let { current ->
                val updated = current.copy(currentSectionIndex = newIdx)
                _activeResponse.value = updated
                viewModelScope.launch { persistDraft(updated) }
            }
            speakText("Section ${newIdx + 1}: ${form.sections[newIdx].title}")
            return true
        }
        return false
    }

    fun goToPreviousSection(): Boolean {
        val currentIdx = _currentSectionIndex.value
        if (currentIdx > 0) {
            val newIdx = currentIdx - 1
            _currentSectionIndex.value = newIdx
            _activeResponse.value?.let { current ->
                val updated = current.copy(currentSectionIndex = newIdx)
                _activeResponse.value = updated
                viewModelScope.launch { persistDraft(updated) }
            }
            return true
        }
        return false
    }

    fun saveDraftAndExit(onSaved: () -> Unit = {}) {
        val current = _activeResponse.value ?: run {
            closeActiveSurvey()
            onSaved()
            return
        }
        draftSaveJob?.cancel()
        viewModelScope.launch {
            val ok = persistDraft(current)
            if (ok) {
                _formSaveMessage.value = "Draft saved safely on this device!"
                speakText("Draft saved safely on this device!")
                closeActiveSurvey()
                onSaved()
            }
        }
    }

    fun submitActiveSurvey(onSuccess: () -> Unit = {}): String? {
        val current = _activeResponse.value ?: return "No survey is open."
        val form = _activeForm.value ?: return "The survey form is unavailable."
        val errors = SurveyValidator.validateForm(form, current)
        if (errors.isNotEmpty()) {
            val firstError = errors.first()
            _currentSectionIndex.value = form.sections.indexOfFirst { section ->
                section.fields.any { it.id == firstError.fieldId }
            }.coerceAtLeast(0)
            return firstError.message
        }

        draftSaveJob?.cancel()
        viewModelScope.launch {
            try {
                surveyRepository.submitSurvey(current, _userRole.value.displayName)
                _formSaveMessage.value = "Survey completed & saved locally!"
                speakText("Survey completed! Saved safely on device.")
                closeActiveSurvey()
                onSuccess()
                if (_syncConfig.value.isConfigured && _syncConfig.value.autoSyncEnabled) {
                    syncEngine.triggerSync(forceManual = false)
                }
            } catch (e: Exception) {
                _storageError.value = e.message ?: "The survey could not be saved."
            }
        }
        return null
    }

    private suspend fun persistDraft(response: SurveyResponse): Boolean {
        return try {
            val saved = surveyRepository.saveDraft(response, _userRole.value.displayName)
            if (_activeResponse.value?.recordId == saved.recordId) {
                _activeResponse.value = saved.copy(attachmentItems = _activeResponse.value?.attachmentItems ?: saved.attachmentItems)
            }
            true
        } catch (e: Exception) {
            _storageError.value = e.message ?: "Draft could not be saved locally."
            false
        }
    }

    fun closeActiveSurvey() {
        _activeForm.value = null
        _activeResponse.value = null
        _currentSectionIndex.value = 0
    }

    fun clearFormMessage() {
        _formSaveMessage.value = null
    }

    fun showMessage(message: String) {
        _formSaveMessage.value = message
    }

    fun deleteResponse(recordId: String) {
        viewModelScope.launch {
            try {
                if (surveyRepository.deleteDraft(recordId, _userRole.value.displayName)) {
                    speakText("Draft removed")
                    _formSaveMessage.value = "Draft discarded."
                }
            } catch (e: Exception) {
                _storageError.value = e.message ?: "The draft could not be removed."
            }
        }
    }

    // --- Form Builder ---

    fun saveCustomForm(form: SurveyForm, onResult: (Result<SurveyForm>) -> Unit) {
        viewModelScope.launch {
            val res = formRepository.saveCustomForm(form, _userRole.value.displayName)
            if (res.isSuccess) {
                _formSaveMessage.value = "Form template '${res.getOrThrow().title}' saved."
            }
            onResult(res)
        }
    }

    fun deleteCustomForm(formId: String) {
        viewModelScope.launch {
            if (formRepository.deleteCustomForm(formId, _userRole.value.displayName)) {
                _formSaveMessage.value = "Custom form deleted."
            }
        }
    }

    // --- Conflict Resolution ---

    fun resolveConflictKeepLocal(recordId: String) {
        viewModelScope.launch {
            syncRepository.resolveConflictKeepLocal(recordId, _userRole.value.displayName)
            _formSaveMessage.value = "Local edits kept and queued for sync."
            if (_syncConfig.value.isConfigured) {
                syncEngine.triggerSync(forceManual = true)
            }
        }
    }

    fun resolveConflictUseServer(recordId: String) {
        viewModelScope.launch {
            syncRepository.resolveConflictUseServer(recordId, _userRole.value.displayName)
            _formSaveMessage.value = "Server record accepted."
        }
    }

    // --- Export ---

    fun formatExport(records: List<SurveyResponse>, format: ExportFormat): String {
        val currentForms = forms.value
        val content = when (format) {
            ExportFormat.CSV -> ExportFormatter.toCsv(records, currentForms)
            ExportFormat.JSON -> ExportFormatter.toJson(records, currentForms)
        }
        viewModelScope.launch {
            syncRepository.addAuditEvent(
                actor = _userRole.value.displayName,
                action = "Data Export",
                resource = "${records.size} record(s)",
                details = "Exported ${format.name} archive"
            )
        }
        return content
    }

    fun resetAllSystemData() {
        viewModelScope.launch {
            try {
                surveyRepository.clearAllOperationalData(_userRole.value.displayName)
                _formSaveMessage.value = "All local survey records and history cleared."
                speakText("Local records cleared.")
            } catch (e: Exception) {
                _storageError.value = e.message ?: "Local data could not be cleared."
            }
        }
    }

    companion object {
        fun factory(application: Application): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    val app = application as FieldSyncApplication
                    return FieldSyncViewModel(application, app.container, enableTts = true) as T
                }
            }
    }
}
