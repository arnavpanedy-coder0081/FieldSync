package com.example.fieldsync.ui.screens

import android.graphics.BitmapFactory
import android.media.MediaPlayer
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.fieldsync.data.models.AttachmentType
import com.example.fieldsync.data.models.SubmissionHistoryItem
import com.example.fieldsync.data.models.SurveyForm
import com.example.fieldsync.data.models.SurveyResponse
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun RecordDetailScreen(
    record: SurveyResponse?,
    form: SurveyForm?,
    history: List<SubmissionHistoryItem>,
    onResolveKeepLocal: (String) -> Unit,
    onResolveUseServer: (String) -> Unit,
    onBack: () -> Unit
) {
    BackHandler { onBack() }

    val dateFormat = remember { SimpleDateFormat("MMM dd, yyyy • HH:mm:ss", Locale.getDefault()) }
    var playingAttachmentId by remember { mutableStateOf<String?>(null) }
    var mediaPlayer by remember { mutableStateOf<MediaPlayer?>(null) }

    DisposableEffect(Unit) {
        onDispose {
            runCatching { mediaPlayer?.stop() }
            runCatching { mediaPlayer?.release() }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        Surface(color = MaterialTheme.colorScheme.surfaceVariant, tonalElevation = 3.dp) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                }
                Spacer(Modifier.width(4.dp))
                Text(
                    text = record?.formTitle ?: "Record Details",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.ExtraBold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        if (record == null) {
            Column(modifier = Modifier.padding(24.dp)) {
                Text("Record could not be found.", style = MaterialTheme.typography.titleMedium)
            }
            return
        }

        val labelMap = remember(form) {
            form?.sections?.flatMap { it.fields }?.associate { it.id to it.label }.orEmpty()
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(16.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Conflict Resolution Card (409)
            if (record.hasConflict) {
                val serverAnswers = remember(record.serverPayloadJson) {
                    parseServerAnswers(record.serverPayloadJson)
                }
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
                    shape = RoundedCornerShape(18.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                Icons.Default.Warning,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onErrorContainer
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = "Version Conflict Detected (409)",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.ExtraBold,
                                color = MaterialTheme.colorScheme.onErrorContainer
                            )
                        }
                        Text(
                            text = record.syncErrorReason ?: "The server holds a newer version (v${record.serverVersion}). Choose which version to keep.",
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            fontSize = 13.sp
                        )

                        if (serverAnswers.isNotEmpty()) {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.surface,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text("Side-by-Side Comparison", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                                    val allKeys = (record.answers.keys + serverAnswers.keys).distinct()
                                    allKeys.forEach { key ->
                                        val localVal = record.answers[key].orEmpty()
                                        val serverVal = serverAnswers[key].orEmpty()
                                        val differs = localVal != serverVal
                                        Column {
                                            Text(
                                                text = labelMap[key] ?: key,
                                                fontWeight = FontWeight.SemiBold,
                                                fontSize = 12.sp,
                                                color = if (differs) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface
                                            )
                                            Text("  Local:  ${localVal.ifBlank { "(blank)" }}", fontSize = 12.sp)
                                            Text("  Server: ${serverVal.ifBlank { "(blank)" }}", fontSize = 12.sp)
                                        }
                                    }
                                }
                            }
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = { onResolveKeepLocal(record.recordId) },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = MaterialTheme.colorScheme.primary
                                ),
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("Keep Local", fontWeight = FontWeight.Bold)
                            }
                            OutlinedButton(
                                onClick = { onResolveUseServer(record.recordId) },
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("Use Server", fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }

            // Metadata Card
            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Record Metadata", fontWeight = FontWeight.ExtraBold, fontSize = 16.sp)
                    MetaRow("Record ID", record.recordId)
                    MetaRow("Sync Status", record.syncStatus.name)
                    MetaRow("Client / Server Ver", "v${record.clientVersion} / v${record.serverVersion}")
                    MetaRow("Idempotency Key", record.idempotencyKey.ifBlank { "(draft)" })
                    MetaRow("Submitted By", record.createdByWorker)
                    MetaRow("Updated", dateFormat.format(Date(record.updatedAt)))
                    if (record.lastSyncedAt > 0L) {
                        MetaRow("Last Synced", dateFormat.format(Date(record.lastSyncedAt)))
                    }
                    record.syncErrorReason?.let { err ->
                        Text("Last Note: $err", color = MaterialTheme.colorScheme.error, fontSize = 12.sp)
                    }
                }
            }

            // Answers Card
            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Captured Answers", fontWeight = FontWeight.ExtraBold, fontSize = 16.sp)
                    if (record.answers.isEmpty()) {
                        Text("No text or numeric answers recorded.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    } else {
                        record.answers.forEach { (fieldId, value) ->
                            Column(modifier = Modifier.fillMaxWidth()) {
                                Text(
                                    text = labelMap[fieldId] ?: fieldId,
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 13.sp,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Text(
                                    text = value.ifBlank { "(blank)" },
                                    fontSize = 15.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }

            // Attachments Card
            if (record.attachmentItems.isNotEmpty()) {
                Card(
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("Attachments (${record.attachmentItems.size})", fontWeight = FontWeight.ExtraBold, fontSize = 16.sp)
                        record.attachmentItems.forEach { att ->
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.surface,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text(
                                        text = "${att.type.name} • ${labelMap[att.fieldId] ?: att.fieldId}",
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 13.sp
                                    )
                                    Text(
                                        text = "Upload: ${att.uploadStatus.name} • ${att.sizeBytes / 1024} KB • SHA-256: ${att.sha256Checksum.take(12)}...",
                                        fontSize = 11.sp,
                                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
                                    )
                                    if (att.type == AttachmentType.PHOTO || att.type == AttachmentType.SIGNATURE) {
                                        val bmp = remember(att.filePath) {
                                            runCatching { BitmapFactory.decodeFile(att.filePath)?.asImageBitmap() }.getOrNull()
                                        }
                                        bmp?.let {
                                            Image(
                                                bitmap = it,
                                                contentDescription = att.type.name,
                                                contentScale = ContentScale.Crop,
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .height(140.dp)
                                                    .clip(RoundedCornerShape(10.dp))
                                            )
                                        }
                                    } else if (att.type == AttachmentType.AUDIO) {
                                        val isPlayingThis = playingAttachmentId == att.attachmentId
                                        OutlinedButton(onClick = {
                                            if (isPlayingThis) {
                                                runCatching { mediaPlayer?.stop(); mediaPlayer?.release() }
                                                mediaPlayer = null
                                                playingAttachmentId = null
                                            } else {
                                                runCatching { mediaPlayer?.stop(); mediaPlayer?.release() }
                                                val mp = MediaPlayer()
                                                runCatching {
                                                    mp.setDataSource(att.filePath)
                                                    mp.prepare()
                                                    mp.setOnCompletionListener {
                                                        playingAttachmentId = null
                                                        mp.release()
                                                        mediaPlayer = null
                                                    }
                                                    mp.start()
                                                    mediaPlayer = mp
                                                    playingAttachmentId = att.attachmentId
                                                }.onFailure {
                                                    mp.release()
                                                }
                                            }
                                        }) {
                                            Icon(
                                                imageVector = if (isPlayingThis) Icons.Default.Stop else Icons.Default.PlayArrow,
                                                contentDescription = null
                                            )
                                            Spacer(Modifier.width(6.dp))
                                            Text(if (isPlayingThis) "Stop Audio" else "Play Voice Note")
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Submission History Card
            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Submission & Sync Timeline", fontWeight = FontWeight.ExtraBold, fontSize = 16.sp)
                    if (history.isEmpty()) {
                        Text("No timeline events recorded yet.", fontSize = 13.sp)
                    } else {
                        history.forEach { ev ->
                            Column(modifier = Modifier.fillMaxWidth()) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = ev.eventType,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 12.sp,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                    Text(
                                        text = dateFormat.format(Date(ev.timestamp)),
                                        fontSize = 11.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
                                    )
                                }
                                Text(ev.details, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MetaRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = label,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.75f)
        )
        Spacer(Modifier.width(8.dp))
        Text(
            text = value,
            fontSize = 12.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

private fun parseServerAnswers(serverJson: String?): Map<String, String> {
    if (serverJson.isNullOrBlank()) return emptyMap()
    return runCatching {
        val obj = JSONObject(serverJson)
        val ansObj = obj.optJSONObject("answers") ?: obj
        val map = linkedMapOf<String, String>()
        ansObj.keys().forEach { k -> map[k] = ansObj.optString(k, "") }
        map
    }.getOrDefault(emptyMap())
}
