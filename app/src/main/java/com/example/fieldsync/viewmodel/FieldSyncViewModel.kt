package com.example.fieldsync.viewmodel

import android.app.Application
import android.speech.tts.TextToSpeech
import androidx.lifecycle.AndroidViewModel
import com.example.fieldsync.data.local.LocalDatabaseManager
import com.example.fieldsync.data.local.SampleData
import com.example.fieldsync.data.models.AuditEvent
import com.example.fieldsync.data.models.SyncOperation
import com.example.fieldsync.data.models.SyncStatus
import com.example.fieldsync.data.models.SurveyForm
import com.example.fieldsync.data.models.SurveyResponse
import com.example.fieldsync.data.models.SurveyValidator
import com.example.fieldsync.data.models.UserRole
import com.example.fieldsync.data.sync.SyncEngine
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.util.Locale

class FieldSyncViewModel(application: Application) : AndroidViewModel(application), TextToSpeech.OnInitListener {

    val db = LocalDatabaseManager(application)
    val syncEngine = SyncEngine(db, application)

    private var tts: TextToSpeech? = TextToSpeech(application, this)
    private var isTtsReady = false

    // State Flows
    private val _userRole = MutableStateFlow(db.getUserRole())
    val userRole: StateFlow<UserRole> = _userRole

    private val _responses = MutableStateFlow<List<SurveyResponse>>(emptyList())
    val responses: StateFlow<List<SurveyResponse>> = _responses

    private val _forms = MutableStateFlow(SampleData.sampleForms)
    val forms: StateFlow<List<SurveyForm>> = _forms

    private val _syncOperations = MutableStateFlow<List<SyncOperation>>(emptyList())
    val syncOperations: StateFlow<List<SyncOperation>> = _syncOperations

    private val _auditEvents = MutableStateFlow<List<AuditEvent>>(emptyList())
    val auditEvents: StateFlow<List<AuditEvent>> = _auditEvents

    private val _largeTextMode = MutableStateFlow(db.isLargeTextMode())
    val largeTextMode: StateFlow<Boolean> = _largeTextMode

    private val _voicePromptsEnabled = MutableStateFlow(db.isVoicePromptsEnabled())
    val voicePromptsEnabled: StateFlow<Boolean> = _voicePromptsEnabled

    // Active Survey Entry State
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
        refreshAllData()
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
        syncEngine.close()
        super.onCleared()
    }

    fun refreshAllData() {
        try {
            db.initializationError?.let { error -> throw IllegalStateException(error) }
            _responses.value = db.getAllResponses()
            _syncOperations.value = db.getAllSyncOperations()
            _auditEvents.value = db.getAuditEvents()
            _userRole.value = db.getUserRole()
            db.clearInitializationError()
            _storageError.value = null
        } catch (error: Exception) {
            _storageError.value = error.message ?: "FieldSync could not read its local data. No files were replaced."
        }
    }

    private fun saveResponseSafely(response: SurveyResponse): Boolean = try {
        db.saveResponse(response)
        true
    } catch (error: Exception) {
        _storageError.value = error.message ?: "FieldSync could not save this record. Keep the app open and try again."
        false
    }

    fun setUserRole(role: UserRole) {
        db.setUserRole(role)
        _userRole.value = role
        refreshAllData()
    }

    fun setLargeTextMode(enabled: Boolean) {
        db.setLargeTextMode(enabled)
        _largeTextMode.value = enabled
    }

    fun setVoicePromptsEnabled(enabled: Boolean) {
        db.setVoicePromptsEnabled(enabled)
        _voicePromptsEnabled.value = enabled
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
            isCompleted = false
        )
        speakText("Starting ${form.title}. Section 1 of ${form.sections.size}")
    }

    fun resumeDraft(response: SurveyResponse) {
        val form = _forms.value.find { it.id == response.formId } ?: _forms.value.first()
        _activeForm.value = form
        _activeResponse.value = response
        _currentSectionIndex.value = response.currentSectionIndex.coerceIn(0, (form.sections.size - 1).coerceAtLeast(0))
        speakText("Resuming draft for ${form.title}")
    }

    fun updateFieldValue(fieldId: String, value: String) {
        val current = _activeResponse.value ?: return
        val updatedAnswers = current.answers.toMutableMap().apply { put(fieldId, value) }
        val updated = current.copy(
            answers = updatedAnswers,
            updatedAt = System.currentTimeMillis()
        )
        _activeResponse.value = updated
        // Auto-save draft locally
        if (saveResponseSafely(updated)) refreshAllData()
    }

    fun goToNextSection(): Boolean {
        val form = _activeForm.value ?: return false
        val currentIdx = _currentSectionIndex.value
        if (currentIdx < form.sections.size - 1) {
            val newIdx = currentIdx + 1
            _currentSectionIndex.value = newIdx
            // Auto-update section in active response
            val current = _activeResponse.value
            if (current != null) {
                val updated = current.copy(currentSectionIndex = newIdx)
                _activeResponse.value = updated
                saveResponseSafely(updated)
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
            val current = _activeResponse.value
            if (current != null) {
                val updated = current.copy(currentSectionIndex = newIdx)
                _activeResponse.value = updated
                saveResponseSafely(updated)
            }
            return true
        }
        return false
    }

    fun saveDraftAndExit() {
        val current = _activeResponse.value ?: return
        if (!saveResponseSafely(current)) return
        _formSaveMessage.value = "Draft saved safely on this device!"
        speakText("Draft saved safely on this device!")
        closeActiveSurvey()
        refreshAllData()
    }

    fun submitActiveSurvey(): String? {
        val current = _activeResponse.value ?: return "No survey is open."
        val form = _activeForm.value ?: return "The survey form is unavailable."
        val missingFields = SurveyValidator.missingRequiredFields(form, current)
        if (missingFields.isNotEmpty()) {
            val firstMissing = missingFields.first()
            _currentSectionIndex.value = form.sections.indexOfFirst { section ->
                section.fields.any { it.id == firstMissing.id }
            }.coerceAtLeast(0)
            return "Complete the required field: ${firstMissing.label}"
        }
        val completed = current.copy(
            isCompleted = true,
            syncStatus = SyncStatus.PENDING_SYNC,
            updatedAt = System.currentTimeMillis()
        )
        if (!saveResponseSafely(completed)) return "The survey could not be saved. It is still open; try again."
        _formSaveMessage.value = "Survey completed & saved locally!"
        speakText("Survey completed! Saved safely on device.")
        
        // Auto trigger sync if online
        syncEngine.triggerSync()
        
        closeActiveSurvey()
        refreshAllData()
        return null
    }

    fun closeActiveSurvey() {
        _activeForm.value = null
        _activeResponse.value = null
        _currentSectionIndex.value = 0
    }

    fun clearFormMessage() {
        _formSaveMessage.value = null
    }

    fun deleteResponse(recordId: String) {
        try {
            if (db.deleteResponse(recordId)) {
                refreshAllData()
                speakText("Draft removed")
            }
        } catch (error: Exception) {
            _storageError.value = error.message ?: "The draft could not be removed."
        }
    }

    fun resetAllSystemData() {
        try {
            db.clearAllData()
            refreshAllData()
            speakText("Local records cleared.")
        } catch (error: Exception) {
            _storageError.value = error.message ?: "Local data could not be cleared."
        }
    }
}
