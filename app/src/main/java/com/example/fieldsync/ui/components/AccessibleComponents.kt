package com.example.fieldsync.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.CloudQueue
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.VolumeUp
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.fieldsync.data.models.ConnectivityState

/**
 * High-Contrast Prominent Header showing connectivity and sync status in plain human words.
 */
@Composable
fun OfflineSyncHeader(
    connectivityState: ConnectivityState,
    pendingSyncCount: Int,
    isLargeText: Boolean,
    onSyncClick: () -> Unit
) {
    val (bgColor, contentColor, icon, textStatus) = when (connectivityState) {
        ConnectivityState.OFFLINE -> Quad(
            Color(0xFFFFF3E0),
            Color(0xFFE65100),
            Icons.Default.CloudOff,
            "OFFLINE MODE • Work is saved safely on this device"
        )
        ConnectivityState.CONNECTING -> Quad(
            Color(0xFFE3F2FD),
            Color(0xFF0D47A1),
            Icons.Default.Refresh,
            "CONNECTING • Reaching server..."
        )
        ConnectivityState.SYNCING -> Quad(
            Color(0xFFE3F2FD),
            Color(0xFF01579B),
            Icons.Default.Refresh,
            "SYNCING • Uploading $pendingSyncCount items..."
        )
        ConnectivityState.SYNCED -> Quad(
            Color(0xFFE8F5E9),
            Color(0xFF1B5E20),
            Icons.Default.Check,
            if (pendingSyncCount > 0) "$pendingSyncCount records waiting for sync" else "No pending changes on this device"
        )
        ConnectivityState.SYNC_ERROR -> Quad(
            Color(0xFFFFEBEE),
            Color(0xFFB71C1C),
            Icons.Default.CloudQueue,
            "SYNC ATTENTION • Your records remain saved here"
        )
        ConnectivityState.SYNC_UNAVAILABLE -> Quad(
            Color(0xFFFFEBEE),
            Color(0xFFB71C1C),
            Icons.Default.CloudQueue,
            "SYNC UNAVAILABLE • Saved on this device"
        )
    }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onSyncClick() },
        color = bgColor,
        tonalElevation = 2.dp
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f)
            ) {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(contentColor.copy(alpha = 0.15f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = contentColor,
                        modifier = Modifier.size(22.dp)
                    )
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column {
                    Text(
                        text = textStatus,
                        fontSize = if (isLargeText) 16.sp else 14.sp,
                        fontWeight = FontWeight.Bold,
                        color = contentColor
                    )
                    if (pendingSyncCount > 0 && connectivityState != ConnectivityState.SYNCING) {
                        Text(
                            text = "Sync service is not configured",
                            fontSize = if (isLargeText) 13.sp else 12.sp,
                            color = contentColor.copy(alpha = 0.8f)
                        )
                    }
                }
            }

            if (pendingSyncCount > 0 || connectivityState == ConnectivityState.SYNC_ERROR) {
                IconButton(onClick = onSyncClick) {
                    Icon(
                        imageVector = Icons.Default.Refresh,
                        contentDescription = "Sync Now",
                        tint = contentColor
                    )
                }
            }
        }
    }
}

private data class Quad<A, B, C, D>(val first: A, val second: B, val third: C, val fourth: D)

/**
 * Large Accessible Touch Target Button designed for age 5+
 */
@Composable
fun AccessibleBigButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    containerColor: Color = MaterialTheme.colorScheme.primary,
    contentColor: Color = Color.White,
    isLargeText: Boolean = false,
    minHeight: Dp = 56.dp,
    enabled: Boolean = true
) {
    Button(
        onClick = onClick,
        modifier = modifier
            .fillMaxWidth()
            .height(minHeight),
        shape = RoundedCornerShape(16.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = containerColor,
            contentColor = contentColor,
            disabledContainerColor = Color.LightGray
        ),
        enabled = enabled,
        elevation = ButtonDefaults.buttonElevation(defaultElevation = 3.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            if (icon != null) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    modifier = Modifier.size(24.dp)
                )
                Spacer(modifier = Modifier.width(10.dp))
            }
            Text(
                text = text,
                fontSize = if (isLargeText) 20.sp else 18.sp,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

/**
 * Speaker Voice Prompt Button to read text aloud for children / non-readers
 */
@Composable
fun SpeakerPromptButton(
    textToSpeak: String,
    onSpeak: (String) -> Unit
) {
    Box(
        modifier = Modifier
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.primaryContainer)
            .clickable { onSpeak(textToSpeak) }
            .padding(8.dp)
    ) {
        Icon(
            imageVector = Icons.AutoMirrored.Filled.VolumeUp,
            contentDescription = "Read aloud",
            tint = MaterialTheme.colorScheme.onPrimaryContainer,
            modifier = Modifier.size(24.dp)
        )
    }
}

/**
 * Big Accessible Card for Survey Items or Drafts
 */
@Composable
fun AccessibleCard(
    title: String,
    subtitle: String,
    badgeText: String,
    badgeColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    isLargeText: Boolean = false
) {
    Card(
        onClick = onClick,
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(18.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (icon != null) {
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(28.dp)
                    )
                }
                Spacer(modifier = Modifier.width(16.dp))
            }

            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = title,
                        fontSize = if (isLargeText) 20.sp else 18.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f)
                    )

                    Surface(
                        color = badgeColor.copy(alpha = 0.18f),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.padding(start = 8.dp)
                    ) {
                        Text(
                            text = badgeText,
                            color = badgeColor,
                            fontSize = if (isLargeText) 13.sp else 12.sp,
                            fontWeight = FontWeight.ExtraBold,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = subtitle,
                    fontSize = if (isLargeText) 16.sp else 14.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f)
                )
            }
        }
    }
}
