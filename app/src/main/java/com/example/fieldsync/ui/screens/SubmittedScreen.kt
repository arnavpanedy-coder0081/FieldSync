package com.example.fieldsync.ui.screens

import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.fieldsync.data.media.MediaStorageManager
import com.example.fieldsync.data.models.ExportFormat
import com.example.fieldsync.data.models.RecordStatusFilter
import com.example.fieldsync.data.models.SurveyResponse
import com.example.fieldsync.data.models.SyncStatus
import com.example.fieldsync.ui.components.ScreenHeading
import com.example.fieldsync.ui.components.SpeakerPromptButton
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun SubmittedScreen(
    submittedList: List<SurveyResponse>,
    isLargeText: Boolean,
    mediaStorage: MediaStorageManager,
    onOpenRecord: (String) -> Unit,
    onFormatExport: (List<SurveyResponse>, ExportFormat) -> String,
    onShowMessage: (String) -> Unit,
    onSpeakText: (String) -> Unit
) {
    val context = LocalContext.current
    val dateFormat = remember { SimpleDateFormat("MMM dd, yyyy • hh:mm a", Locale.getDefault()) }
    var searchQuery by remember { mutableStateOf("") }
    var statusFilter by remember { mutableStateOf(RecordStatusFilter.ALL) }
    var pendingExportFormat by remember { mutableStateOf(ExportFormat.CSV) }

    val filteredList = submittedList.filter { record ->
        val matchesStatus = when (statusFilter) {
            RecordStatusFilter.ALL -> true
            RecordStatusFilter.PENDING -> record.syncStatus == SyncStatus.PENDING_SYNC || record.syncStatus == SyncStatus.SYNCING
            RecordStatusFilter.SYNCED -> record.syncStatus == SyncStatus.SYNCED
            RecordStatusFilter.ERROR -> record.syncStatus == SyncStatus.SYNC_ERROR
            RecordStatusFilter.CONFLICT -> record.hasConflict || record.syncStatus == SyncStatus.CONFLICT
        }
        val matchesQuery = searchQuery.isBlank() ||
            record.formTitle.contains(searchQuery, ignoreCase = true) ||
            record.recordId.contains(searchQuery, ignoreCase = true) ||
            record.answers.values.any { it.contains(searchQuery, ignoreCase = true) }
        matchesStatus && matchesQuery
    }

    val saveDocumentLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("*/*")
    ) { uri ->
        if (uri != null) {
            runCatching {
                val payload = onFormatExport(filteredList, pendingExportFormat)
                context.contentResolver.openOutputStream(uri)?.use { out ->
                    out.write(payload.toByteArray(Charsets.UTF_8))
                } ?: error("Cannot write to destination")
                onShowMessage("Exported ${filteredList.size} record(s) as ${pendingExportFormat.name}.")
            }.onFailure { err ->
                onShowMessage("Export failed: ${err.message}")
            }
        }
    }

    fun shareExport(format: ExportFormat) {
        if (filteredList.isEmpty()) {
            onShowMessage("No matching records to export.")
            return
        }
        runCatching {
            val payload = onFormatExport(filteredList, format)
            val file = mediaStorage.writeExportFile(
                "fieldsync_export_${System.currentTimeMillis()}.${format.extension}",
                payload
            )
            val uri = mediaStorage.getFileProviderUri(file)
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = format.mimeType
                putExtra(Intent.EXTRA_STREAM, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(Intent.createChooser(intent, "Share ${format.label}"))
        }.onFailure { err ->
            onShowMessage("Share failed: ${err.message}")
        }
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
                text = "Submitted Records (${submittedList.size})",
                isLargeText = isLargeText,
                modifier = Modifier.weight(1f)
            )
            SpeakerPromptButton(
                textToSpeak = "These are completed surveys saved on this device. You can search, filter, inspect details, or export them.",
                onSpeak = onSpeakText
            )
        }

        Spacer(modifier = Modifier.height(12.dp))

        OutlinedTextField(
            value = searchQuery,
            onValueChange = { searchQuery = it },
            modifier = Modifier.fillMaxWidth(),
            placeholder = { Text("Search by title, ID, or answer...") },
            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
            shape = RoundedCornerShape(16.dp),
            singleLine = true
        )

        Spacer(modifier = Modifier.height(10.dp))

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            RecordStatusFilter.entries.forEach { filter ->
                FilterChip(
                    selected = statusFilter == filter,
                    onClick = { statusFilter = filter },
                    label = { Text(filter.label) }
                )
            }
        }

        if (filteredList.isNotEmpty()) {
            Spacer(modifier = Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = {
                        pendingExportFormat = ExportFormat.CSV
                        saveDocumentLauncher.launch("fieldsync_export_${System.currentTimeMillis()}.csv")
                    },
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Save CSV", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
                OutlinedButton(
                    onClick = {
                        pendingExportFormat = ExportFormat.JSON
                        saveDocumentLauncher.launch("fieldsync_export_${System.currentTimeMillis()}.json")
                    },
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Save JSON", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
                OutlinedButton(
                    onClick = { shareExport(ExportFormat.CSV) },
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Icon(Icons.Default.Share, contentDescription = "Share CSV", modifier = Modifier.size(16.dp))
                }
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        if (filteredList.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(32.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(
                        imageVector = Icons.Default.CheckCircle,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.45f),
                        modifier = Modifier.size(64.dp)
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(
                        text = if (submittedList.isEmpty()) "No submitted surveys yet!" else "No matching records",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.7f)
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Completed surveys are stored securely on this device and queued for sync.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.6f)
                    )
                }
            }
        } else {
            LazyColumn(modifier = Modifier.fillMaxSize()) {
                items(filteredList, key = { it.recordId }) { response ->
                    val (badgeText, badgeColor, icon) = when {
                        response.hasConflict || response.syncStatus == SyncStatus.CONFLICT ->
                            Triple("CONFLICT", MaterialTheme.colorScheme.error, Icons.Default.Warning)
                        response.syncStatus == SyncStatus.SYNCED ->
                            Triple("SYNCED", MaterialTheme.colorScheme.tertiary, Icons.Default.CloudDone)
                        response.syncStatus == SyncStatus.PENDING_SYNC ->
                            Triple("PENDING SYNC", MaterialTheme.colorScheme.primary, Icons.Default.Sync)
                        response.syncStatus == SyncStatus.SYNCING ->
                            Triple("SYNCING", MaterialTheme.colorScheme.primary, Icons.Default.Sync)
                        else ->
                            Triple("NEEDS ATTENTION", MaterialTheme.colorScheme.error, Icons.Default.CloudOff)
                    }

                    Card(
                        onClick = { onOpenRecord(response.recordId) },
                        shape = RoundedCornerShape(20.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 6.dp)
                    ) {
                        Column(modifier = Modifier.padding(18.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(40.dp)
                                            .clip(CircleShape)
                                            .background(badgeColor.copy(alpha = 0.16f)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = icon,
                                            contentDescription = null,
                                            tint = badgeColor,
                                            modifier = Modifier.size(22.dp)
                                        )
                                    }
                                    Spacer(modifier = Modifier.width(12.dp))
                                    Column {
                                        Text(
                                            text = response.formTitle,
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        Text(
                                            text = dateFormat.format(Date(response.updatedAt)),
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.75f)
                                        )
                                    }
                                }

                                Surface(
                                    color = badgeColor.copy(alpha = 0.18f),
                                    shape = RoundedCornerShape(10.dp)
                                ) {
                                    Text(
                                        text = badgeText,
                                        color = badgeColor,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.height(10.dp))

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "v${response.clientVersion} • ${response.answers.size} answers • ${response.attachmentItems.size} files",
                                    fontSize = 12.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.75f)
                                )
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        text = if (response.hasConflict) "Resolve" else "Inspect",
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                    Spacer(Modifier.width(4.dp))
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                                        contentDescription = "Inspect record",
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
