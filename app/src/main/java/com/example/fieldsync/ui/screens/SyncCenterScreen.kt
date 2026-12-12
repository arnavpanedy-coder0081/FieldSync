package com.example.fieldsync.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Cloud
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.fieldsync.data.models.ConnectivityState
import com.example.fieldsync.data.models.SubmissionHistoryItem
import com.example.fieldsync.data.models.SyncConfig
import com.example.fieldsync.data.models.SyncOperation
import com.example.fieldsync.data.models.SyncStatus
import com.example.fieldsync.ui.components.AccessibleBigButton
import com.example.fieldsync.ui.components.ScreenHeading
import com.example.fieldsync.ui.components.SpeakerPromptButton
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun SyncCenterScreen(
    connectivityState: ConnectivityState,
    networkLabel: String,
    syncConfig: SyncConfig,
    isSimulatedOffline: Boolean,
    lastSyncTimestamp: Long,
    lastSyncMessage: String?,
    syncOperations: List<SyncOperation>,
    submissionHistory: List<SubmissionHistoryItem>,
    isSyncing: Boolean,
    isLargeText: Boolean,
    onToggleOfflineMode: (Boolean) -> Unit,
    onTriggerSync: () -> Unit,
    onRetryFailed: () -> Unit,
    onOpenRecord: (String) -> Unit,
    onSpeakText: (String) -> Unit
) {
    val dateFormat = remember { SimpleDateFormat("MMM dd, yyyy • HH:mm:ss", Locale.getDefault()) }
    val pendingOps = syncOperations.filter {
        it.status == SyncStatus.PENDING_SYNC ||
            it.status == SyncStatus.SYNC_ERROR ||
            it.status == SyncStatus.SYNCING ||
            it.status == SyncStatus.CONFLICT
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .padding(16.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            ScreenHeading(
                text = "Sync Center",
                isLargeText = isLargeText,
                modifier = Modifier.weight(1f)
            )
            SpeakerPromptButton(
                textToSpeak = "Sync Center shows your network connection, queued submissions, retry backoff status, and recent sync history.",
                onSpeak = onSpeakText
            )
        }

        Spacer(modifier = Modifier.height(14.dp))

        val (cardBg, cardContent) = when (connectivityState) {
            ConnectivityState.OFFLINE -> MaterialTheme.colorScheme.secondaryContainer to MaterialTheme.colorScheme.onSecondaryContainer
            ConnectivityState.SYNCING, ConnectivityState.CONNECTING -> MaterialTheme.colorScheme.primaryContainer to MaterialTheme.colorScheme.onPrimaryContainer
            ConnectivityState.SYNCED -> MaterialTheme.colorScheme.tertiaryContainer to MaterialTheme.colorScheme.onTertiaryContainer
            ConnectivityState.SYNC_ERROR -> MaterialTheme.colorScheme.errorContainer to MaterialTheme.colorScheme.onErrorContainer
            ConnectivityState.SYNC_UNAVAILABLE -> MaterialTheme.colorScheme.surfaceVariant to MaterialTheme.colorScheme.onSurfaceVariant
        }

        Card(
            shape = RoundedCornerShape(24.dp),
            colors = CardDefaults.cardColors(containerColor = cardBg),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(18.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = if (connectivityState == ConnectivityState.OFFLINE) Icons.Default.CloudOff else Icons.Default.Cloud,
                        contentDescription = null,
                        tint = cardContent,
                        modifier = Modifier.size(30.dp)
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Column {
                        Text(
                            text = "${connectivityState.label} ($networkLabel)",
                            fontSize = 18.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = cardContent
                        )
                        Text(
                            text = if (syncConfig.isConfigured) {
                                "Endpoint: ${syncConfig.baseUrl}"
                            } else {
                                "No backend server configured (set in Settings)"
                            },
                            fontSize = 12.sp,
                            color = cardContent.copy(alpha = 0.85f)
                        )
                        Text(
                            text = if (lastSyncTimestamp == 0L) {
                                "No server sync completed yet"
                            } else {
                                "Last synced: ${dateFormat.format(Date(lastSyncTimestamp))}"
                            },
                            fontSize = 12.sp,
                            color = cardContent.copy(alpha = 0.85f)
                        )
                    }
                }

                lastSyncMessage?.let { msg ->
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = msg,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = cardContent
                    )
                }

                Spacer(modifier = Modifier.height(14.dp))

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    AccessibleBigButton(
                        text = if (isSyncing) "Syncing..." else "Sync Now",
                        onClick = onTriggerSync,
                        icon = Icons.Default.Refresh,
                        enabled = connectivityState != ConnectivityState.OFFLINE && !isSyncing,
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                        isLargeText = isLargeText,
                        modifier = Modifier.weight(1.3f),
                        minHeight = 50.dp
                    )
                    if (pendingOps.any { it.status == SyncStatus.SYNC_ERROR }) {
                        OutlinedButton(
                            onClick = onRetryFailed,
                            enabled = connectivityState != ConnectivityState.OFFLINE && !isSyncing,
                            modifier = Modifier
                                .weight(1f)
                                .height(50.dp),
                            shape = RoundedCornerShape(16.dp)
                        ) {
                            Text("Retry Failed", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        Card(
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Simulate Offline Mode",
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = "Test offline capture and automatic reconnection queuing.",
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.75f)
                    )
                }

                Switch(
                    checked = isSimulatedOffline,
                    onCheckedChange = onToggleOfflineMode
                )
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            item {
                Text(
                    text = "Pending Sync Queue (${pendingOps.size})",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onBackground
                )
            }

            if (pendingOps.isEmpty()) {
                item {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 16.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Default.CheckCircle,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.tertiary
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                "No records waiting in the sync queue.",
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.75f)
                            )
                        }
                    }
                }
            } else {
                items(pendingOps, key = { it.operationId }) { op ->
                    Card(
                        onClick = { onOpenRecord(op.recordId) },
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    op.formTitle,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 15.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    "Op: ${op.operationType} • Retries: ${op.retryCount} • ID: ${op.recordId.take(8)}",
                                    fontSize = 12.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.75f)
                                )
                                if (op.nextAttemptAt in 1 until Long.MAX_VALUE) {
                                    Text(
                                        "Next retry: ${dateFormat.format(Date(op.nextAttemptAt))}",
                                        fontSize = 11.sp,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                                op.errorMessage?.let { err ->
                                    Text(
                                        "Reason: $err",
                                        fontSize = 12.sp,
                                        color = MaterialTheme.colorScheme.error
                                    )
                                }
                            }

                            val pillBg = if (op.status == SyncStatus.SYNC_ERROR || op.status == SyncStatus.CONFLICT) {
                                MaterialTheme.colorScheme.errorContainer
                            } else {
                                MaterialTheme.colorScheme.primaryContainer
                            }
                            val pillFg = if (op.status == SyncStatus.SYNC_ERROR || op.status == SyncStatus.CONFLICT) {
                                MaterialTheme.colorScheme.onErrorContainer
                            } else {
                                MaterialTheme.colorScheme.onPrimaryContainer
                            }
                            Surface(color = pillBg, shape = RoundedCornerShape(10.dp)) {
                                Text(
                                    text = op.status.name,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = pillFg,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                        }
                    }
                }
            }

            if (submissionHistory.isNotEmpty()) {
                item {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = "Recent Sync & Submission History",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                }
                items(submissionHistory.take(15), key = { it.historyId }) { item ->
                    Card(
                        onClick = { onOpenRecord(item.recordId) },
                        shape = RoundedCornerShape(14.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "${item.formTitle} • ${item.eventType}",
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 13.sp,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Text(
                                    text = dateFormat.format(Date(item.timestamp)),
                                    fontSize = 11.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
                                )
                            }
                            Text(
                                text = item.details,
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }
}
