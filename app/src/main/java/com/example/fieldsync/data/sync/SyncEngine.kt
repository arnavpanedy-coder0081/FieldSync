package com.example.fieldsync.data.sync

import android.content.Context
import com.example.fieldsync.data.local.LocalDatabaseManager
import com.example.fieldsync.data.models.ConnectivityState
import com.example.fieldsync.data.models.SyncStatus
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicBoolean

/** Tracks device connectivity and preserves queued records until a server is configured. */
class SyncEngine(private val db: LocalDatabaseManager, context: Context) {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val networkMonitor = NetworkMonitor(context.applicationContext)
    private val syncInProgress = AtomicBoolean(false)

    // Simulated network condition override (user toggleable)
    private val _isSimulatedOffline = MutableStateFlow(false)
    val isSimulatedOffline: StateFlow<Boolean> = _isSimulatedOffline

    private val _connectivityState = MutableStateFlow(
        if (networkMonitor.isOnline.value) ConnectivityState.SYNC_UNAVAILABLE else ConnectivityState.OFFLINE
    )
    val connectivityState: StateFlow<ConnectivityState> = _connectivityState

    private val _lastSyncTimestamp = MutableStateFlow(0L)
    val lastSyncTimestamp: StateFlow<Long> = _lastSyncTimestamp

    private val _isSyncing = MutableStateFlow(false)
    val isSyncing: StateFlow<Boolean> = _isSyncing

    init {
        scope.launch {
            networkMonitor.isOnline.collect { online ->
                if (!_isSimulatedOffline.value && !_isSyncing.value) {
                    _connectivityState.value = if (online) {
                        ConnectivityState.SYNC_UNAVAILABLE
                    } else {
                        ConnectivityState.OFFLINE
                    }
                }
            }
        }
    }

    fun setSimulatedOffline(offline: Boolean) {
        _isSimulatedOffline.value = offline
        _connectivityState.value = when {
            offline || !networkMonitor.isOnline.value -> ConnectivityState.OFFLINE
            else -> ConnectivityState.SYNC_UNAVAILABLE
        }
        db.addAuditEvent("Connectivity Changed", "Network Sensor", if (offline) "Switched to Simulated Offline" else "Switched to Online")
    }

    fun triggerSync() {
        if (_isSimulatedOffline.value || !networkMonitor.isOnline.value) {
            _connectivityState.value = ConnectivityState.OFFLINE
            return
        }

        if (!syncInProgress.compareAndSet(false, true)) return

        scope.launch {
            _isSyncing.value = true
            try {
                val pendingOps = db.getAllSyncOperations().filter {
                    it.status == SyncStatus.PENDING_SYNC || it.status == SyncStatus.SYNC_ERROR
                }

                if (pendingOps.isNotEmpty()) {
                    val message = "Sync service is not configured. This record is still saved on this device."
                    val pendingIds = pendingOps.mapTo(mutableSetOf()) { it.operationId }
                    val allOperations = db.getAllSyncOperations().map { operation ->
                        if (operation.operationId in pendingIds) {
                            db.updateResponseSyncStatus(operation.recordId, SyncStatus.SYNC_ERROR, message)
                            operation.copy(
                                status = SyncStatus.SYNC_ERROR,
                                retryCount = operation.retryCount + 1,
                                errorMessage = message
                            )
                        } else operation
                    }
                    db.saveOperationsToDisk(allOperations)
                    db.addAuditEvent("Sync Not Available", "Sync Service", "No server endpoint is configured; ${pendingOps.size} record(s) remain on this device")
                    _connectivityState.value = ConnectivityState.SYNC_ERROR
                } else {
                    _connectivityState.value = ConnectivityState.SYNC_UNAVAILABLE
                }
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                _connectivityState.value = ConnectivityState.SYNC_ERROR
            } finally {
                _isSyncing.value = false
                syncInProgress.set(false)
            }
        }
    }

    fun close() {
        networkMonitor.close()
        scope.cancel()
    }
}
