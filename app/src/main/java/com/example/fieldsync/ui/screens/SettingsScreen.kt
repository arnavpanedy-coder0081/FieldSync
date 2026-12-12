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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.FormatSize
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.fieldsync.data.models.AuditEvent
import com.example.fieldsync.data.models.ConflictResolutionPolicy
import com.example.fieldsync.data.models.SyncConfig
import com.example.fieldsync.data.models.ThemeMode
import com.example.fieldsync.data.models.UserRole
import com.example.fieldsync.ui.components.AccessibleBigButton
import com.example.fieldsync.ui.components.PinVerificationDialog
import com.example.fieldsync.ui.components.ScreenHeading
import com.example.fieldsync.ui.components.SpeakerPromptButton
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun SettingsScreen(
    userRole: UserRole,
    workerName: String,
    themeMode: ThemeMode,
    syncConfig: SyncConfig,
    hasAdminPin: Boolean,
    isLargeText: Boolean,
    isVoicePromptsEnabled: Boolean,
    auditEvents: List<AuditEvent>,
    onSetRole: (UserRole) -> Unit,
    onSetWorkerName: (String) -> Unit,
    onSetThemeMode: (ThemeMode) -> Unit,
    onSaveBackendConfig: (String, String, Boolean, Boolean, ConflictResolutionPolicy) -> Result<Unit>,
    onClearAuthToken: () -> Unit,
    onTestConnection: suspend (String, String) -> Result<String>,
    onSetAdminPin: (String) -> Result<Unit>,
    onClearAdminPin: () -> Unit,
    onVerifyAdminPin: (String) -> Boolean,
    onSetLargeText: (Boolean) -> Unit,
    onSetVoicePrompts: (Boolean) -> Unit,
    onResetData: () -> Unit,
    onSpeakText: (String) -> Unit
) {
    val coroutineScope = rememberCoroutineScope()
    val dateFormat = remember { SimpleDateFormat("MMM dd, HH:mm:ss", Locale.getDefault()) }

    var showResetDialog by remember { mutableStateOf(false) }
    var showAuditLog by remember { mutableStateOf(false) }
    var showPinSetupDialog by remember { mutableStateOf(false) }
    var pendingPinAction by remember { mutableStateOf<(() -> Unit)?>(null) }

    var workerInput by remember(workerName) { mutableStateOf(workerName) }
    var urlInput by remember(syncConfig.baseUrl) { mutableStateOf(syncConfig.baseUrl) }
    var tokenInput by remember { mutableStateOf("") }
    var autoSyncInput by remember(syncConfig.autoSyncEnabled) { mutableStateOf(syncConfig.autoSyncEnabled) }
    var wifiOnlyInput by remember(syncConfig.wifiOnlySync) { mutableStateOf(syncConfig.wifiOnlySync) }
    var conflictPolicyInput by remember(syncConfig.conflictPolicy) { mutableStateOf(syncConfig.conflictPolicy) }
    var configStatusText by remember { mutableStateOf<String?>(null) }
    var isTestingConnection by remember { mutableStateOf(false) }

    fun runWithOptionalPin(action: () -> Unit) {
        if (hasAdminPin) {
            pendingPinAction = action
        } else {
            action()
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .padding(16.dp)
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            ScreenHeading(
                text = "Settings & Security",
                isLargeText = isLargeText,
                modifier = Modifier.weight(1f)
            )
            SpeakerPromptButton(
                textToSpeak = "Settings lets you configure server sync, security PIN, theme, user role, accessibility, and local data.",
                onSpeak = onSpeakText
            )
        }

        // Theme & Profile Card
        Text("Appearance & Worker Profile", fontWeight = FontWeight.Bold, fontSize = 17.sp)
        Card(
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Color Theme", fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ThemeMode.entries.forEach { mode ->
                        FilterChip(
                            selected = themeMode == mode,
                            onClick = { onSetThemeMode(mode) },
                            label = { Text(mode.label, fontSize = 12.sp) }
                        )
                    }
                }

                OutlinedTextField(
                    value = workerInput,
                    onValueChange = {
                        workerInput = it
                        onSetWorkerName(it)
                    },
                    label = { Text("Field Worker Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }

        // Backend Sync & Auth Card
        Text("Backend Sync & Authentication", fontWeight = FontWeight.Bold, fontSize = 17.sp)
        Card(
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = urlInput,
                    onValueChange = {
                        urlInput = it
                        configStatusText = null
                    },
                    label = { Text("Server Base URL (HTTPS)") },
                    placeholder = { Text("https://api.example.org") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = tokenInput,
                    onValueChange = { tokenInput = it },
                    label = {
                        Text(
                            if (syncConfig.hasAuthToken) "Bearer Token (stored encrypted — enter to replace)"
                            else "Bearer API Token"
                        )
                    },
                    visualTransformation = PasswordVisualTransformation(),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Auto-sync when online", fontWeight = FontWeight.SemiBold)
                    Switch(checked = autoSyncInput, onCheckedChange = { autoSyncInput = it })
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Sync on Wi-Fi only", fontWeight = FontWeight.SemiBold)
                    Switch(checked = wifiOnlyInput, onCheckedChange = { wifiOnlyInput = it })
                }

                Text("Conflict Resolution Policy", fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                ConflictResolutionPolicy.entries.forEach { policy ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { conflictPolicyInput = policy }
                            .padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(
                            selected = conflictPolicyInput == policy,
                            onClick = { conflictPolicyInput = policy }
                        )
                        Spacer(Modifier.width(8.dp))
                        Column {
                            Text(policy.label, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                            Text(
                                policy.description,
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.75f)
                            )
                        }
                    }
                }

                configStatusText?.let { status ->
                    Text(
                        text = status,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = {
                            val res = onSaveBackendConfig(
                                urlInput,
                                tokenInput,
                                autoSyncInput,
                                wifiOnlyInput,
                                conflictPolicyInput
                            )
                            res.onSuccess {
                                tokenInput = ""
                                configStatusText = "Configuration saved securely with Keystore encryption."
                            }.onFailure { err ->
                                configStatusText = err.message ?: "Invalid server configuration."
                            }
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Save Config", fontWeight = FontWeight.Bold)
                    }
                    OutlinedButton(
                        enabled = !isTestingConnection && urlInput.isNotBlank(),
                        onClick = {
                            isTestingConnection = true
                            configStatusText = "Checking server health..."
                            coroutineScope.launch {
                                val res = onTestConnection(urlInput, tokenInput)
                                isTestingConnection = false
                                configStatusText = res.fold(
                                    onSuccess = { it },
                                    onFailure = { it.message ?: "Connection failed" }
                                )
                            }
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(if (isTestingConnection) "Testing..." else "Test Server")
                    }
                }

                if (syncConfig.hasAuthToken) {
                    OutlinedButton(
                        onClick = {
                            onClearAuthToken()
                            configStatusText = "Stored API token cleared."
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Clear Stored API Token")
                    }
                }
            }
        }

        // Role & Security PIN Card
        Text("Workspace Role & Local PIN", fontWeight = FontWeight.Bold, fontSize = 17.sp)
        Card(
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Local role selection changes UI tools. Server API tokens enforce backend authorization.",
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.78f)
                )
                UserRole.entries.forEach { role ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                val requiresPin = hasAdminPin &&
                                    (role == UserRole.SUPERVISOR || role == UserRole.ADMINISTRATOR) &&
                                    userRole != role
                                if (requiresPin) {
                                    runWithOptionalPin { onSetRole(role) }
                                } else {
                                    onSetRole(role)
                                }
                            }
                            .padding(vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(
                            selected = userRole == role,
                            onClick = { onSetRole(role) }
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Column {
                            Text(role.displayName, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                            Text(
                                role.description,
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.75f)
                            )
                        }
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = { showPinSetupDialog = true },
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Default.Lock, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text(if (hasAdminPin) "Change PIN" else "Set Admin PIN")
                    }
                    if (hasAdminPin) {
                        OutlinedButton(
                            onClick = { runWithOptionalPin { onClearAdminPin() } },
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Remove PIN")
                        }
                    }
                }
            }
        }

        // Accessibility Card
        Text("Accessibility", fontWeight = FontWeight.Bold, fontSize = 17.sp)
        Card(
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                        Icon(imageVector = Icons.Default.FormatSize, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(modifier = Modifier.width(12.dp))
                        Column {
                            Text("Large Font Size Mode", fontWeight = FontWeight.Bold, fontSize = 15.sp)
                            Text(
                                "Enlarges text labels for outdoor readability",
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.75f)
                            )
                        }
                    }
                    Switch(checked = isLargeText, onCheckedChange = onSetLargeText)
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                        Icon(imageVector = Icons.AutoMirrored.Filled.VolumeUp, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(modifier = Modifier.width(12.dp))
                        Column {
                            Text("Voice Assistance Prompts", fontWeight = FontWeight.Bold, fontSize = 15.sp)
                            Text(
                                "Reads prompts aloud when speaker button is tapped",
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.75f)
                            )
                        }
                    }
                    Switch(checked = isVoicePromptsEnabled, onCheckedChange = onSetVoicePrompts)
                }
            }
        }

        // Supervisor / Admin Audit Log
        if (userRole == UserRole.SUPERVISOR || userRole == UserRole.ADMINISTRATOR) {
            Text("Supervisor & Audit Controls", fontWeight = FontWeight.Bold, fontSize = 17.sp)
            AccessibleBigButton(
                text = if (showAuditLog) "Hide Audit Log" else "View Audit Log (${auditEvents.size})",
                onClick = { showAuditLog = !showAuditLog },
                icon = Icons.Default.AdminPanelSettings,
                containerColor = MaterialTheme.colorScheme.secondary,
                contentColor = MaterialTheme.colorScheme.onSecondary,
                isLargeText = isLargeText
            )

            if (showAuditLog) {
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Recent Audit Trail", fontWeight = FontWeight.Bold, fontSize = 15.sp)
                        auditEvents.take(20).forEach { ev ->
                            Column {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        "${ev.actor} • ${ev.action}",
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 12.sp,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                    Text(
                                        dateFormat.format(Date(ev.timestamp)),
                                        fontSize = 11.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
                                    )
                                }
                                Text("${ev.resource}: ${ev.details}", fontSize = 12.sp)
                            }
                        }
                    }
                }
            }
        }

        // Local Storage & Reset
        Text("Local Storage & Safety", fontWeight = FontWeight.Bold, fontSize = 17.sp)
        AccessibleBigButton(
            text = "Reset All Local Storage",
            onClick = { runWithOptionalPin { showResetDialog = true } },
            icon = Icons.Default.DeleteSweep,
            containerColor = MaterialTheme.colorScheme.error,
            contentColor = MaterialTheme.colorScheme.onError,
            isLargeText = isLargeText
        )
    }

    if (showResetDialog) {
        AlertDialog(
            onDismissRequest = { showResetDialog = false },
            title = { Text("Reset Local Storage?", fontWeight = FontWeight.Bold) },
            text = { Text("This permanently deletes all local survey records, drafts, attachments, and sync history.") },
            confirmButton = {
                TextButton(onClick = {
                    onResetData()
                    showResetDialog = false
                }) {
                    Text("Reset All Data", color = MaterialTheme.colorScheme.error, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showResetDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }

    if (showPinSetupDialog) {
        var newPin by remember { mutableStateOf("") }
        var pinErr by remember { mutableStateOf<String?>(null) }
        AlertDialog(
            onDismissRequest = { showPinSetupDialog = false },
            title = { Text("Set Supervisor / Admin PIN", fontWeight = FontWeight.Bold) },
            text = {
                Column {
                    Text("Enter a 4 to 12 digit PIN to protect role elevation and data resets.")
                    Spacer(Modifier.height(10.dp))
                    OutlinedTextField(
                        value = newPin,
                        onValueChange = {
                            newPin = it
                            pinErr = null
                        },
                        label = { Text("New PIN") },
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    pinErr?.let { Text(it, color = MaterialTheme.colorScheme.error, fontSize = 12.sp) }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    onSetAdminPin(newPin)
                        .onSuccess { showPinSetupDialog = false }
                        .onFailure { pinErr = it.message ?: "Invalid PIN" }
                }) {
                    Text("Save PIN", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showPinSetupDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }

    pendingPinAction?.let { action ->
        PinVerificationDialog(
            title = "Security PIN Required",
            message = "Enter your FieldSync PIN to continue.",
            onDismiss = { pendingPinAction = null },
            onVerify = onVerifyAdminPin,
            onVerified = {
                pendingPinAction = null
                action()
            }
        )
    }
}
