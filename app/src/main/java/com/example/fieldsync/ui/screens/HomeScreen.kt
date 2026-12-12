package com.example.fieldsync.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.filled.Warning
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.fieldsync.data.models.ConnectivityState
import com.example.fieldsync.data.models.SurveyForm
import com.example.fieldsync.data.models.SurveyResponse
import com.example.fieldsync.data.models.SyncStatus
import com.example.fieldsync.data.models.UserRole
import com.example.fieldsync.ui.components.AccessibleBigButton
import com.example.fieldsync.ui.components.AccessibleCard
import com.example.fieldsync.ui.components.OfflineSyncHeader
import com.example.fieldsync.ui.components.ScreenHeading
import com.example.fieldsync.ui.components.SpeakerPromptButton

@Composable
fun HomeScreen(
    userRole: UserRole,
    workerName: String,
    connectivityState: ConnectivityState,
    networkLabel: String,
    isServerConfigured: Boolean,
    responses: List<SurveyResponse>,
    forms: List<SurveyForm>,
    isLargeText: Boolean,
    onStartSurvey: (SurveyForm) -> Unit,
    onResumeDraft: (SurveyResponse) -> Unit,
    onNavigateToSurveys: () -> Unit,
    onNavigateToDrafts: () -> Unit,
    onNavigateToSubmitted: () -> Unit,
    onNavigateToSync: () -> Unit,
    onOpenRecord: (String) -> Unit,
    onSpeakText: (String) -> Unit
) {
    val drafts = responses.filter { !it.isCompleted }
    val submitted = responses.filter { it.isCompleted }
    val pendingSyncCount = submitted.count {
        it.syncStatus == SyncStatus.PENDING_SYNC ||
            it.syncStatus == SyncStatus.SYNC_ERROR ||
            it.syncStatus == SyncStatus.CONFLICT
    }
    val conflicts = submitted.filter { it.hasConflict || it.syncStatus == SyncStatus.CONFLICT }

    val primaryNextForm = forms.firstOrNull()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        OfflineSyncHeader(
            connectivityState = connectivityState,
            pendingSyncCount = pendingSyncCount,
            isServerConfigured = isServerConfigured,
            networkLabel = networkLabel,
            isLargeText = isLargeText,
            onSyncClick = onNavigateToSync
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(16.dp)
                .verticalScroll(rememberScrollState())
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    ScreenHeading(
                        text = "Welcome, $workerName",
                        isLargeText = isLargeText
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
                    textToSpeak = "Welcome to FieldSync. Tap Start Survey below to capture field data even without internet.",
                    onSpeak = onSpeakText
                )
            }

            Spacer(modifier = Modifier.height(18.dp))

            // Conflict Alert Card (if any 409 conflicts need review)
            if (conflicts.isNotEmpty()) {
                val firstConflict = conflicts.first()
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
                    shape = RoundedCornerShape(20.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Default.Warning,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onErrorContainer
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "${conflicts.size} Sync Conflict(s) Need Review",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onErrorContainer
                            )
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "Tap below to compare local and server edits for ${firstConflict.formTitle}.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onErrorContainer
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        AccessibleBigButton(
                            text = "Resolve Conflict",
                            onClick = { onOpenRecord(firstConflict.recordId) },
                            containerColor = MaterialTheme.colorScheme.error,
                            contentColor = MaterialTheme.colorScheme.onError,
                            isLargeText = isLargeText,
                            minHeight = 48.dp
                        )
                    }
                }
                Spacer(modifier = Modifier.height(16.dp))
            }

            // Primary Quick Action
            if (drafts.isNotEmpty()) {
                val latestDraft = drafts.first()
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
                    shape = RoundedCornerShape(20.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(18.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Default.EditNote,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.size(28.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Unfinished Draft Waiting",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSecondaryContainer
                            )
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = latestDraft.formTitle,
                            style = MaterialTheme.typography.bodyLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                        Spacer(modifier = Modifier.height(14.dp))
                        AccessibleBigButton(
                            text = "Continue Saved Draft",
                            onClick = { onResumeDraft(latestDraft) },
                            icon = Icons.Default.PlayArrow,
                            containerColor = MaterialTheme.colorScheme.secondary,
                            contentColor = MaterialTheme.colorScheme.onSecondary,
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
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                    isLargeText = isLargeText,
                    minHeight = 60.dp
                )
                Spacer(modifier = Modifier.height(18.dp))
            }

            Text(
                text = "Today's Work Summary",
                style = if (isLargeText) MaterialTheme.typography.titleLarge else MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onBackground
            )
            Spacer(modifier = Modifier.height(10.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                SummaryStatCard(
                    title = "Forms",
                    count = forms.size,
                    color = MaterialTheme.colorScheme.primary,
                    icon = Icons.AutoMirrored.Filled.Assignment,
                    onClick = onNavigateToSurveys,
                    modifier = Modifier.weight(1f),
                    isLargeText = isLargeText
                )
                SummaryStatCard(
                    title = "Saved Drafts",
                    count = drafts.size,
                    color = MaterialTheme.colorScheme.secondary,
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
                    color = MaterialTheme.colorScheme.tertiary,
                    icon = Icons.Default.CheckCircle,
                    onClick = onNavigateToSubmitted,
                    modifier = Modifier.weight(1f),
                    isLargeText = isLargeText
                )
                SummaryStatCard(
                    title = "Pending Sync",
                    count = pendingSyncCount,
                    color = if (pendingSyncCount > 0) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    icon = Icons.Default.Sync,
                    onClick = onNavigateToSync,
                    modifier = Modifier.weight(1f),
                    isLargeText = isLargeText
                )
            }

            Spacer(modifier = Modifier.height(22.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Assigned Field Surveys",
                    style = if (isLargeText) MaterialTheme.typography.titleLarge else MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Text(
                    text = "See All (${forms.size})",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable { onNavigateToSurveys() }
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                )
            }

            Spacer(modifier = Modifier.height(8.dp))

            forms.forEach { form ->
                AccessibleCard(
                    title = form.title,
                    subtitle = "${form.category} • ~${form.estimatedMinutes} min",
                    badgeText = if (form.isBuiltIn) "START" else "CUSTOM",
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
    icon: ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    isLargeText: Boolean = false
) {
    Card(
        onClick = onClick,
        modifier = modifier,
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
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
                        .background(color.copy(alpha = 0.18f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(imageVector = icon, contentDescription = null, tint = color, modifier = Modifier.size(20.dp))
                }
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                    contentDescription = null,
                    tint = color.copy(alpha = 0.7f),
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
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
