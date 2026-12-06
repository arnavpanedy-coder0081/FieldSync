package com.example.fieldsync.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.FormatSize
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.fieldsync.data.models.AuditEvent
import com.example.fieldsync.data.models.UserRole
import com.example.fieldsync.ui.components.AccessibleBigButton
import com.example.fieldsync.ui.components.SpeakerPromptButton
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun SettingsScreen(
    userRole: UserRole,
    isLargeText: Boolean,
    isVoicePromptsEnabled: Boolean,
    auditEvents: List<AuditEvent>,
    onSetRole: (UserRole) -> Unit,
    onSetLargeText: (Boolean) -> Unit,
    onSetVoicePrompts: (Boolean) -> Unit,
    onResetData: () -> Unit,
    onSpeakText: (String) -> Unit
) {
    var showResetDialog by remember { mutableStateOf(false) }
    var showAuditLog by remember { mutableStateOf(false) }
    val dateFormat = SimpleDateFormat("MMM dd, HH:mm:ss", Locale.getDefault())

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .padding(16.dp)
            .verticalScroll(rememberScrollState())
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Settings & Accessibility",
                style = if (isLargeText) MaterialTheme.typography.headlineLarge else MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.ExtraBold,
                modifier = Modifier.weight(1f)
            )
            SpeakerPromptButton(
                textToSpeak = "Settings allows changing user role, text size, voice speaker prompts, and clearing local storage.",
                onSpeak = onSpeakText
            )
        }

        Spacer(modifier = Modifier.height(20.dp))

        // Role Switcher Section
        Text("User Profile & System Role", fontWeight = FontWeight.Bold, fontSize = 18.sp)
        Spacer(modifier = Modifier.height(8.dp))

        Card(
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                UserRole.entries.forEach { role ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onSetRole(role) }
                            .padding(vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(
                            selected = userRole == role,
                            onClick = { onSetRole(role) }
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Column {
                            Text(role.displayName, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                            Text(role.description, fontSize = 12.sp, color = Color.Gray)
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(20.dp))

        // Accessibility Settings Section
        Text("Accessibility", fontWeight = FontWeight.Bold, fontSize = 18.sp)
        Spacer(modifier = Modifier.height(8.dp))

        Card(
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(imageVector = Icons.Default.FormatSize, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(modifier = Modifier.width(12.dp))
                        Column {
                            Text("Large Font Size Mode", fontWeight = FontWeight.Bold, fontSize = 16.sp)
                            Text("Enlarges text labels for easy reading outdoors", fontSize = 12.sp, color = Color.Gray)
                        }
                    }
                    Switch(checked = isLargeText, onCheckedChange = onSetLargeText)
                }

                Spacer(modifier = Modifier.height(12.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(imageVector = Icons.AutoMirrored.Filled.VolumeUp, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(modifier = Modifier.width(12.dp))
                        Column {
                            Text("Voice Assistance Prompts", fontWeight = FontWeight.Bold, fontSize = 16.sp)
                            Text("Reads questions aloud when speaker icon is tapped", fontSize = 12.sp, color = Color.Gray)
                        }
                    }
                    Switch(checked = isVoicePromptsEnabled, onCheckedChange = onSetVoicePrompts)
                }
            }
        }

        Spacer(modifier = Modifier.height(20.dp))

        // Supervisor / Admin Tools
        if (userRole == UserRole.SUPERVISOR || userRole == UserRole.ADMINISTRATOR) {
            Text("Supervisor & Audit Controls", fontWeight = FontWeight.Bold, fontSize = 18.sp)
            Spacer(modifier = Modifier.height(8.dp))

            AccessibleBigButton(
                text = if (showAuditLog) "Hide System Audit Log" else "📋 View Audit Log (${auditEvents.size})",
                onClick = { showAuditLog = !showAuditLog },
                icon = Icons.Default.AdminPanelSettings,
                containerColor = MaterialTheme.colorScheme.secondary,
                isLargeText = isLargeText
            )

            if (showAuditLog) {
                Spacer(modifier = Modifier.height(10.dp))
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = Color.White),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Text("Recent Audit Trail", fontWeight = FontWeight.Bold, fontSize = 16.sp)
                        Spacer(modifier = Modifier.height(8.dp))
                        auditEvents.take(15).forEach { ev ->
                            Column(modifier = Modifier.padding(vertical = 4.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text("${ev.actor} • ${ev.action}", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = MaterialTheme.colorScheme.primary)
                                    Text(dateFormat.format(Date(ev.timestamp)), fontSize = 11.sp, color = Color.Gray)
                                }
                                Text("${ev.resource}: ${ev.details}", fontSize = 12.sp, color = Color.DarkGray)
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(20.dp))
        }

        // Storage & Reset Section
        Text("Local Storage & Safety", fontWeight = FontWeight.Bold, fontSize = 18.sp)
        Spacer(modifier = Modifier.height(8.dp))

        AccessibleBigButton(
            text = "🗑 Reset All Local Storage",
            onClick = { showResetDialog = true },
            icon = Icons.Default.DeleteSweep,
            containerColor = Color(0xFFC62828),
            isLargeText = isLargeText
        )

        if (showResetDialog) {
            AlertDialog(
                onDismissRequest = { showResetDialog = false },
                title = { Text("Reset Local Storage?", fontWeight = FontWeight.Bold) },
                text = { Text("This will clear all local survey responses, draft files, and sync queue. Are you sure?") },
                confirmButton = {
                    TextButton(onClick = {
                        onResetData()
                        showResetDialog = false
                    }) {
                        Text("Reset All Data", color = Color.Red, fontWeight = FontWeight.Bold)
                    }
                },
                dismissButton = {
                    TextButton(onClick = { showResetDialog = false }) {
                        Text("Cancel")
                    }
                }
            )
        }
    }
}
