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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Cloud
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.fieldsync.data.models.ConnectivityState
import com.example.fieldsync.data.models.SyncOperation
import com.example.fieldsync.data.models.SyncStatus
import com.example.fieldsync.ui.components.AccessibleBigButton
import com.example.fieldsync.ui.components.SpeakerPromptButton
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun SyncCenterScreen(
    connectivityState: ConnectivityState,
    isSimulatedOffline: Boolean,
    lastSyncTimestamp: Long,
    syncOperations: List<SyncOperation>,
    isSyncing: Boolean,
    isLargeText: Boolean,
    onToggleOfflineMode: (Boolean) -> Unit,
    onTriggerSync: () -> Unit,
    onSpeakText: (String) -> Unit
) {
    val dateFormat = SimpleDateFormat("MMM dd, yyyy • hh:mm:ss a", Locale.getDefault())
    val pendingOps = syncOperations.filter { it.status == SyncStatus.PENDING_SYNC || it.status == SyncStatus.SYNC_ERROR }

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
            Text(
                text = "Sync Center",
                style = if (isLargeText) MaterialTheme.typography.headlineLarge else MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.ExtraBold,
                modifier = Modifier.weight(1f)
            )
            SpeakerPromptButton(
                textToSpeak = "Sync Center shows your connection and any records waiting for a configured server.",
                onSpeak = onSpeakText
            )
        }

        Spacer(modifier = Modifier.height(16.dp))

        // Main Status Card
        Card(
            shape = RoundedCornerShape(24.dp),
            colors = CardDefaults.cardColors(
                containerColor = when (connectivityState) {
                    ConnectivityState.OFFLINE -> Color(0xFFFFF3E0)
                    ConnectivityState.SYNCING, ConnectivityState.CONNECTING -> Color(0xFFE3F2FD)
                    ConnectivityState.SYNCED -> Color(0xFFE8F5E9)
                    ConnectivityState.SYNC_ERROR -> Color(0xFFFFEBEE)
                    ConnectivityState.SYNC_UNAVAILABLE -> Color(0xFFFFEBEE)
                }
            ),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(20.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = if (connectivityState == ConnectivityState.OFFLINE) Icons.Default.CloudOff else Icons.Default.Cloud,
                        contentDescription = null,
                        tint = if (isSimulatedOffline) Color(0xFFE65100) else Color(0xFF1B5E20),
                        modifier = Modifier.size(32.dp)
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Column {
                        Text(
                            text = connectivityState.label,
                            fontSize = 20.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = Color.Black
                        )
                        Text(
                            text = if (lastSyncTimestamp == 0L) "No successful sync yet" else "Last sync: ${dateFormat.format(Date(lastSyncTimestamp))}",
                            fontSize = 12.sp,
                            color = Color.DarkGray
                        )
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                AccessibleBigButton(
                    text = if (isSyncing) "Syncing in progress..." else "Sync Now 🔄",
                    onClick = onTriggerSync,
                    enabled = connectivityState != ConnectivityState.OFFLINE && !isSyncing,
                    containerColor = MaterialTheme.colorScheme.primary,
                    isLargeText = isLargeText
                )
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        // Network Simulator Control Card
        Card(
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Simulate Offline Mode",
                        fontWeight = FontWeight.Bold,
                        fontSize = 16.sp
                    )
                    Text(
                        text = "Toggle to test how FieldSync behaves with no cellular network signal.",
                        fontSize = 12.sp,
                        color = Color.Gray
                    )
                }

                Switch(
                    checked = isSimulatedOffline,
                    onCheckedChange = onToggleOfflineMode,
                    colors = SwitchDefaults.colors(checkedThumbColor = Color(0xFFE65100))
                )
            }
        }

        Spacer(modifier = Modifier.height(20.dp))

        Text(
            text = "Pending Sync Queue (${pendingOps.size})",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold
        )
        Spacer(modifier = Modifier.height(8.dp))

        if (pendingOps.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(24.dp),
                contentAlignment = Alignment.Center
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(imageVector = Icons.Default.CheckCircle, contentDescription = null, tint = Color(0xFF2E7D32))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("No records are waiting to sync.", fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        } else {
            LazyColumn(modifier = Modifier.fillMaxSize()) {
                items(pendingOps) { op ->
                    Card(
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = Color.White),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(op.formTitle, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                                Text("Op: ${op.operationType} • Record ID: ${op.recordId.take(8)}...", fontSize = 12.sp, color = Color.Gray)
                                if (op.errorMessage != null) {
                                    Text("Reason: ${op.errorMessage}", fontSize = 12.sp, color = Color.Red)
                                }
                            }

                            Surface(
                                color = if (op.status == SyncStatus.SYNC_ERROR) Color(0xFFFFEBEE) else Color(0xFFE3F2FD),
                                shape = RoundedCornerShape(10.dp)
                            ) {
                                Text(
                                    text = op.status.name,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (op.status == SyncStatus.SYNC_ERROR) Color.Red else Color(0xFF0D47A1),
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
