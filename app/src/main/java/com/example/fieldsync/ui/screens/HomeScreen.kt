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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.Assignment
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.EditNote
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.fieldsync.data.models.ConnectivityState
import com.example.fieldsync.data.models.SyncStatus
import com.example.fieldsync.data.models.SurveyForm
import com.example.fieldsync.data.models.SurveyResponse
import com.example.fieldsync.data.models.UserRole
import com.example.fieldsync.ui.components.AccessibleBigButton
import com.example.fieldsync.ui.components.AccessibleCard
import com.example.fieldsync.ui.components.OfflineSyncHeader
import com.example.fieldsync.ui.components.SpeakerPromptButton

@Composable
fun HomeScreen(
    userRole: UserRole,
    connectivityState: ConnectivityState,
    responses: List<SurveyResponse>,
    forms: List<SurveyForm>,
    isLargeText: Boolean,
    onStartSurvey: (SurveyForm) -> Unit,
    onResumeDraft: (SurveyResponse) -> Unit,
    onNavigateToSurveys: () -> Unit,
    onNavigateToDrafts: () -> Unit,
    onNavigateToSync: () -> Unit,
    onSpeakText: (String) -> Unit
) {
    val drafts = responses.filter { !it.isCompleted }
    val submitted = responses.filter { it.isCompleted }
    val pendingSyncCount = submitted.count { it.syncStatus == SyncStatus.PENDING_SYNC || it.syncStatus == SyncStatus.SYNC_ERROR }

    val primaryNextForm = forms.firstOrNull()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        // Offline / Sync Status Header Bar
        OfflineSyncHeader(
            connectivityState = connectivityState,
            pendingSyncCount = pendingSyncCount,
            isLargeText = isLargeText,
            onSyncClick = onNavigateToSync
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(16.dp)
                .verticalScroll(rememberScrollState())
        ) {
            // Role & Greeting Banner
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "Welcome, ${userRole.displayName}",
                        style = if (isLargeText) MaterialTheme.typography.headlineLarge else MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.ExtraBold,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Surface(
                        color = MaterialTheme.colorScheme.primaryContainer,
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text(
                            text = "Role: ${userRole.displayName}",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                }

                SpeakerPromptButton(
                    textToSpeak = "Welcome to FieldSync. Tap Start Survey below to capture field data without internet connection.",
                    onSpeak = onSpeakText
                )
            }

            Spacer(modifier = Modifier.height(20.dp))

            // Primary Big Quick Action
            if (drafts.isNotEmpty()) {
                val latestDraft = drafts.first()
                Card(
                    colors = CardDefaults.cardColors(containerColor = Color(0xFFFFF3E0)),
                    shape = RoundedCornerShape(20.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(18.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Default.EditNote,
                                contentDescription = null,
                                tint = Color(0xFFE65100),
                                modifier = Modifier.size(28.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Unfinished Draft Waiting",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFFE65100)
                            )
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = latestDraft.formTitle,
                            style = MaterialTheme.typography.bodyLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = Color(0xFF5D4037)
                        )
                        Spacer(modifier = Modifier.height(14.dp))
                        AccessibleBigButton(
                            text = "Continue Saved Draft",
                            onClick = { onResumeDraft(latestDraft) },
                            icon = Icons.Default.PlayArrow,
                            containerColor = Color(0xFFE65100),
                            isLargeText = isLargeText
                        )
                    }
                }
                Spacer(modifier = Modifier.height(18.dp))
            } else if (primaryNextForm != null) {
                AccessibleBigButton(
                    text = "Start Next Survey",
                    onClick = { onStartSurvey(primaryNextForm) },
                    icon = Icons.Default.PlayArrow,
                    containerColor = MaterialTheme.colorScheme.primary,
                    isLargeText = isLargeText,
                    minHeight = 64.dp
                )
                Spacer(modifier = Modifier.height(18.dp))
            }

            // Simple Status Counters Grid (Big & Easy to read)
            Text(
                text = "Today's Work Summary",
                style = if (isLargeText) MaterialTheme.typography.titleLarge else MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
            Spacer(modifier = Modifier.height(10.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                SummaryStatCard(
                    title = "Assigned",
                    count = forms.size,
                    color = Color(0xFF1976D2),
                    icon = Icons.AutoMirrored.Filled.Assignment,
                    onClick = onNavigateToSurveys,
                    modifier = Modifier.weight(1f),
                    isLargeText = isLargeText
                )
                SummaryStatCard(
                    title = "Saved Drafts",
                    count = drafts.size,
                    color = Color(0xFFF57C00),
                    icon = Icons.Default.EditNote,
                    onClick = onNavigateToDrafts,
                    modifier = Modifier.weight(1f),
                    isLargeText = isLargeText
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                SummaryStatCard(
                    title = "Submitted",
                    count = submitted.size,
                    color = Color(0xFF388E3C),
                    icon = Icons.Default.CheckCircle,
                    onClick = onNavigateToSurveys,
                    modifier = Modifier.weight(1f),
                    isLargeText = isLargeText
                )
                SummaryStatCard(
                    title = "Ready to Sync",
                    count = pendingSyncCount,
                    color = if (pendingSyncCount > 0) Color(0xFF0288D1) else Color(0xFF757575),
                    icon = Icons.Default.Sync,
                    onClick = onNavigateToSync,
                    modifier = Modifier.weight(1f),
                    isLargeText = isLargeText
                )
            }

            Spacer(modifier = Modifier.height(24.dp))

            // Assigned Forms List
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Assigned Field Surveys",
                    style = if (isLargeText) MaterialTheme.typography.titleLarge else MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "See All (${forms.size})",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.clip(RoundedCornerShape(8.dp))
                )
            }

            Spacer(modifier = Modifier.height(8.dp))

            forms.forEach { form ->
                AccessibleCard(
                    title = form.title,
                    subtitle = "${form.category} • ~${form.estimatedMinutes} min",
                    badgeText = "TAP TO START",
                    badgeColor = MaterialTheme.colorScheme.primary,
                    onClick = { onStartSurvey(form) },
                    icon = Icons.AutoMirrored.Filled.Assignment,
                    isLargeText = isLargeText
                )
            }
        }
    }
}

@Composable
private fun SummaryStatCard(
    title: String,
    count: Int,
    color: Color,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    isLargeText: Boolean = false
) {
    Card(
        onClick = onClick,
        modifier = modifier,
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = color.copy(alpha = 0.12f))
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            horizontalAlignment = Alignment.Start
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(color.copy(alpha = 0.2f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(imageVector = icon, contentDescription = null, tint = color, modifier = Modifier.size(20.dp))
                }
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                    contentDescription = null,
                    tint = color.copy(alpha = 0.6f),
                    modifier = Modifier.size(18.dp)
                )
            }
            Spacer(modifier = Modifier.height(12.dp))
            Text(
                text = count.toString(),
                style = if (isLargeText) MaterialTheme.typography.headlineLarge else MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.ExtraBold,
                color = color
            )
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.8f)
            )
        }
    }
}
