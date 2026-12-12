package com.example.fieldsync.data.sync

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import com.example.fieldsync.data.models.AttachmentUploadStatus
import com.example.fieldsync.data.models.ConflictResolutionPolicy
import com.example.fieldsync.data.models.ConnectivityState
import com.example.fieldsync.data.models.SyncOperation
import com.example.fieldsync.data.models.SyncStatus
import com.example.fieldsync.data.repository.SurveyRepository
import com.example.fieldsync.data.repository.SyncRepository
import com.example.fieldsync.data.security.SecurePreferences
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.concurrent.TimeUnit

data class SyncRunSummary(
    val attempted: Int = 0,
    val succeeded: Int = 0,
    val conflicts: Int = 0,
    val failed: Int = 0,
    val message: String = ""
)

class SyncEngine(
    private val context: Context,
    private val surveyRepository: SurveyRepository,
    private val syncRepository: SyncRepository,
    private val apiClient: FieldSyncApiClient,
    private val prefs: SecurePreferences,
    private val networkMonitor: NetworkStatusProvider = NetworkMonitor(context.applicationContext),
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val enableWorkScheduling: Boolean = true
) {
    private val scope = CoroutineScope(SupervisorJob() + ioDispatcher)
    private val syncMutex = Mutex()

    private val _isSimulatedOffline = MutableStateFlow(false)
    val isSimulatedOffline: StateFlow<Boolean> = _isSimulatedOffline

    val networkState: StateFlow<NetworkState> = networkMonitor.networkState

    private val _connectivityState = MutableStateFlow(computeIdleConnectivityState())
    val connectivityState: StateFlow<ConnectivityState> = _connectivityState

    private val _lastSyncTimestamp = MutableStateFlow(prefs.getLastSyncTimestamp())
    val lastSyncTimestamp: StateFlow<Long> = _lastSyncTimestamp

    private val _isSyncing = MutableStateFlow(false)
    val isSyncing: StateFlow<Boolean> = _isSyncing

    private val _lastSyncMessage = MutableStateFlow<String?>(null)
    val lastSyncMessage: StateFlow<String?> = _lastSyncMessage

    init {
        scope.launch {
            var wasOnline = networkMonitor.isOnline.value
            networkMonitor.networkState.collect { net ->
                if (!_isSyncing.value) {
                    _connectivityState.value = computeIdleConnectivityState(net)
                }
                val reconnected = !wasOnline && net.isOnline
                wasOnline = net.isOnline
                if (reconnected) {
                    onNetworkReconnected(net)
                }
            }
        }
    }

    fun refreshConnectivityState() {
        if (!_isSyncing.value) {
            _connectivityState.value = computeIdleConnectivityState()
        }
    }

    private fun computeIdleConnectivityState(net: NetworkState = networkMonitor.networkState.value): ConnectivityState {
        if (_isSimulatedOffline.value || !net.isOnline) return ConnectivityState.OFFLINE
        val config = prefs.getSyncConfig()
        if (!config.isConfigured) return ConnectivityState.SYNC_UNAVAILABLE
        return ConnectivityState.SYNCED
    }

    private suspend fun onNetworkReconnected(net: NetworkState) {
        val config = prefs.getSyncConfig()
        if (_isSimulatedOffline.value || !net.isOnline || !config.isConfigured || !config.autoSyncEnabled) {
            return
        }
        if (config.wifiOnlySync && net.isMetered) {
            _lastSyncMessage.value = "Waiting for Wi-Fi before auto-syncing."
            return
        }
        val activeOps = syncRepository.getActiveQueue()
        if (activeOps.isNotEmpty()) {
            syncNowInternal(forceManual = false)
        }
    }

    fun setSimulatedOffline(offline: Boolean) {
        _isSimulatedOffline.value = offline
        _connectivityState.value = computeIdleConnectivityState()
        scope.launch {
            syncRepository.addAuditEvent(
                actor = prefs.getUserRole().displayName,
                action = "Connectivity Changed",
                resource = "Network Sensor",
                details = if (offline) "Switched to Simulated Offline" else "Restored Live Network Detection"
            )
        }
        if (!offline) {
            val net = networkMonitor.networkState.value
            val config = prefs.getSyncConfig()
            if (net.isOnline && config.isConfigured && config.autoSyncEnabled) {
                triggerSync(forceManual = false)
            }
        }
    }

    fun scheduleBackgroundSync() {
        if (!enableWorkScheduling) return
        val config = prefs.getSyncConfig()
        if (!config.isConfigured || !config.autoSyncEnabled) return

        val networkType = if (config.wifiOnlySync) NetworkType.UNMETERED else NetworkType.CONNECTED
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(networkType)
            .build()

        val request = OneTimeWorkRequestBuilder<FieldSyncWorker>()
            .setConstraints(constraints)
            .setBackoffCriteria(
                BackoffPolicy.EXPONENTIAL,
                BackoffCalculator.DEFAULT_BASE_DELAY_MS,
                TimeUnit.MILLISECONDS
            )
            .build()

        runCatching {
            WorkManager.getInstance(context.applicationContext).enqueueUniqueWork(
                UNIQUE_SYNC_WORK_NAME,
                ExistingWorkPolicy.KEEP,
                request
            )
        }
    }

    fun triggerSync(forceManual: Boolean = true) {
        scope.launch {
            syncNowInternal(forceManual = forceManual)
        }
    }

    suspend fun syncNowBlocking(forceManual: Boolean = true): SyncRunSummary =
        syncNowInternal(forceManual = forceManual)

    fun retryFailedNow() {
        scope.launch {
            syncRepository.requeueAllPendingOrFailed()
            syncNowInternal(forceManual = true)
        }
    }

    suspend fun testConnection(baseUrl: String, authToken: String): Result<String> =
        apiClient.checkHealth(baseUrl, authToken)

    private suspend fun syncNowInternal(forceManual: Boolean): SyncRunSummary = syncMutex.withLock {
        val net = networkMonitor.networkState.value
        if (_isSimulatedOffline.value || !net.isOnline) {
            _connectivityState.value = ConnectivityState.OFFLINE
            return SyncRunSummary(message = "Offline. Records remain safely stored on this device.")
        }

        val config = prefs.getSyncConfig()
        if (!config.isConfigured) {
            _connectivityState.value = ConnectivityState.SYNC_UNAVAILABLE
            _lastSyncMessage.value = "Sync server is not configured. Records remain saved locally."
            return SyncRunSummary(message = "Sync server is not configured.")
        }

        if (!forceManual && config.wifiOnlySync && net.isMetered) {
            return SyncRunSummary(message = "Deferred on metered cellular connection (Wi-Fi-only enabled).")
        }

        val now = System.currentTimeMillis()
        val allActive = syncRepository.getActiveQueue()
        val eligible = allActive.filter { op ->
            forceManual || (op.retryCount < BackoffCalculator.MAX_RETRY_ATTEMPTS && op.nextAttemptAt <= now)
        }
        if (eligible.isEmpty()) {
            _connectivityState.value = if (allActive.any { it.status == SyncStatus.SYNC_ERROR }) {
                ConnectivityState.SYNC_ERROR
            } else {
                ConnectivityState.SYNCED
            }
            return SyncRunSummary(message = "No eligible operations ready to sync.")
        }

        _isSyncing.value = true
        _connectivityState.value = ConnectivityState.SYNCING

        var succeeded = 0
        var conflicts = 0
        var failed = 0
        val authToken = prefs.getAuthToken()
        val actor = prefs.getUserRole().displayName

        try {
            for (operation in eligible) {
                val record = surveyRepository.getResponseById(operation.recordId)
                if (record == null) {
                    syncRepository.markPermanentFailure(operation, "Local record missing", null)
                    failed++
                    continue
                }

                syncRepository.markSyncing(operation)

                // Step 1: Upload pending binary attachments before submitting JSON record
                var attachmentFailed = false
                for (att in record.attachmentItems.filter { it.uploadStatus != AttachmentUploadStatus.UPLOADED }) {
                    when (val attRes = apiClient.uploadAttachment(config.baseUrl, authToken, att, record.idempotencyKey)) {
                        is ApiAttachmentResult.Success -> {
                            syncRepository.markAttachmentUploaded(att.attachmentId, attRes.remoteUrl)
                        }
                        is ApiAttachmentResult.Failure -> {
                            attachmentFailed = true
                            handleFailure(operation, attRes.message, attRes.httpCode, attRes.isRetryable)
                            failed++
                            break
                        }
                    }
                }
                if (attachmentFailed) continue

                val refreshedRecord = surveyRepository.getResponseById(operation.recordId) ?: record
                when (val result = apiClient.submitRecord(config.baseUrl, authToken, refreshedRecord)) {
                    is ApiSubmissionResult.Success -> {
                        syncRepository.markSyncSuccess(operation, result.serverVersion, result.syncedAt, result.httpCode)
                        prefs.setLastSyncTimestamp(result.syncedAt)
                        _lastSyncTimestamp.value = result.syncedAt
                        succeeded++
                    }
                    is ApiSubmissionResult.Conflict -> {
                        when (config.conflictPolicy) {
                            ConflictResolutionPolicy.CLIENT_WINS -> {
                                syncRepository.markConflictDetected(
                                    operation, result.serverVersion, result.serverPayloadJson, result.message
                                )
                                syncRepository.resolveConflictKeepLocal(operation.recordId, actor)
                                conflicts++
                            }
                            ConflictResolutionPolicy.SERVER_WINS -> {
                                syncRepository.markConflictDetected(
                                    operation, result.serverVersion, result.serverPayloadJson, result.message
                                )
                                syncRepository.resolveConflictUseServer(operation.recordId, actor)
                                succeeded++
                            }
                            ConflictResolutionPolicy.MANUAL -> {
                                syncRepository.markConflictDetected(
                                    operation, result.serverVersion, result.serverPayloadJson, result.message
                                )
                                conflicts++
                            }
                        }
                    }
                    is ApiSubmissionResult.AuthError -> {
                        syncRepository.markPermanentFailure(operation, result.message, result.httpCode)
                        failed++
                    }
                    is ApiSubmissionResult.ValidationError -> {
                        syncRepository.markPermanentFailure(operation, result.message, result.httpCode)
                        failed++
                    }
                    is ApiSubmissionResult.TransientError -> {
                        handleFailure(operation, result.message, result.httpCode, isRetryable = true)
                        failed++
                    }
                }
            }

            _connectivityState.value = when {
                failed > 0 || conflicts > 0 -> ConnectivityState.SYNC_ERROR
                else -> ConnectivityState.SYNCED
            }
            val msg = buildString {
                if (succeeded > 0) append("Synced $succeeded record(s). ")
                if (conflicts > 0) append("$conflicts conflict(s) need attention. ")
                if (failed > 0) append("$failed failed; scheduled for retry.")
            }.trim().ifBlank { "Sync complete." }
            _lastSyncMessage.value = msg
            return SyncRunSummary(
                attempted = eligible.size,
                succeeded = succeeded,
                conflicts = conflicts,
                failed = failed,
                message = msg
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            _connectivityState.value = ConnectivityState.SYNC_ERROR
            val msg = e.message ?: "Unexpected sync failure"
            _lastSyncMessage.value = msg
            return SyncRunSummary(attempted = eligible.size, failed = eligible.size, message = msg)
        } finally {
            _isSyncing.value = false
        }
    }

    private suspend fun handleFailure(
        operation: SyncOperation,
        message: String,
        httpCode: Int?,
        isRetryable: Boolean
    ) {
        if (!isRetryable || operation.retryCount + 1 >= BackoffCalculator.MAX_RETRY_ATTEMPTS) {
            syncRepository.markPermanentFailure(operation, message, httpCode)
        } else {
            val delayMs = BackoffCalculator.computeDelayMs(operation.retryCount)
            val nextAttemptAt = System.currentTimeMillis() + delayMs
            syncRepository.markRetryScheduled(operation, message, nextAttemptAt, httpCode)
            scheduleBackgroundSync()
        }
    }

    fun close() {
        networkMonitor.close()
        scope.cancel()
    }

    companion object {
        const val UNIQUE_SYNC_WORK_NAME = "fieldsync_background_sync"
    }
}

private suspend fun SyncRepository.markPermanentFailure(
    operation: SyncOperation,
    errorMessage: String,
    httpCode: Int?
) {
    markRetryScheduled(
        operation = operation,
        errorMessage = errorMessage,
        nextAttemptAt = Long.MAX_VALUE,
        httpStatusCode = httpCode
    )
}
