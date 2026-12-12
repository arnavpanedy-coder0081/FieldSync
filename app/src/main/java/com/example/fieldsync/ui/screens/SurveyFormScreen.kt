package com.example.fieldsync.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaPlayer
import android.media.MediaRecorder
import android.net.Uri
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CalendarToday
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Draw
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarOutline
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.example.fieldsync.data.media.MediaStorageManager
import com.example.fieldsync.data.models.AttachmentItem
import com.example.fieldsync.data.models.AttachmentType
import com.example.fieldsync.data.models.FieldType
import com.example.fieldsync.data.models.FormField
import com.example.fieldsync.data.models.SurveyForm
import com.example.fieldsync.data.models.SurveyResponse
import com.example.fieldsync.data.models.SurveyValidator
import com.example.fieldsync.ui.components.AccessibleBigButton
import com.example.fieldsync.ui.components.SignaturePadDialog
import com.example.fieldsync.ui.components.SpeakerPromptButton
import kotlinx.coroutines.delay
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

@Composable
fun SurveyFormScreen(
    form: SurveyForm,
    response: SurveyResponse,
    currentSectionIndex: Int,
    isLargeText: Boolean,
    mediaStorage: MediaStorageManager,
    onUpdateAnswer: (fieldId: String, value: String) -> Unit,
    onAttachCapturedPhoto: (fieldId: String, file: File) -> Unit,
    onAttachGalleryImage: (fieldId: String, uri: Uri) -> Unit,
    onAttachAudioRecording: (fieldId: String, file: File, durationMs: Long) -> Unit,
    onAttachSignatureBitmap: (fieldId: String, bitmap: Bitmap) -> Unit,
    onRemoveAttachment: (AttachmentItem) -> Unit,
    onNextSection: () -> Boolean,
    onPrevSection: () -> Boolean,
    onSaveDraft: () -> Unit,
    onSubmitSurvey: () -> String?,
    onShowMessage: (String) -> Unit,
    onSpeakText: (String) -> Unit
) {
    BackHandler { onSaveDraft() }

    var validationMessage by remember(response.recordId) { mutableStateOf<String?>(null) }
    var showInlineErrors by remember(response.recordId, currentSectionIndex) { mutableStateOf(false) }

    val currentSection = form.sections.getOrNull(currentSectionIndex) ?: form.sections.first()
    val totalSections = form.sections.size.coerceAtLeast(1)
    val progress = (currentSectionIndex + 1).toFloat() / totalSections

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        Surface(
            color = MaterialTheme.colorScheme.surfaceVariant,
            tonalElevation = 3.dp
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                        IconButton(onClick = onSaveDraft) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = "Back and Save Draft",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = form.title,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    OutlinedButton(
                        onClick = onSaveDraft,
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(imageVector = Icons.Default.Save, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Save Draft", fontWeight = FontWeight.Bold)
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    LinearProgressIndicator(
                        progress = { progress },
                        modifier = Modifier
                            .weight(1f)
                            .height(10.dp)
                            .clip(RoundedCornerShape(5.dp)),
                        color = MaterialTheme.colorScheme.primary,
                        trackColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.2f)
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Text(
                        text = "Section ${currentSectionIndex + 1} of $totalSections",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(16.dp)
                .verticalScroll(rememberScrollState())
        ) {
            validationMessage?.let { message ->
                Surface(
                    color = MaterialTheme.colorScheme.errorContainer,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 12.dp)
                        .semantics { liveRegion = LiveRegionMode.Polite }
                ) {
                    Text(
                        text = message,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = currentSection.title,
                        fontSize = if (isLargeText) 24.sp else 21.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    if (currentSection.description.isNotEmpty()) {
                        Text(
                            text = currentSection.description,
                            fontSize = if (isLargeText) 16.sp else 14.sp,
                            color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.72f)
                        )
                    }
                }

                SpeakerPromptButton(
                    textToSpeak = "${currentSection.title}. ${currentSection.description}",
                    onSpeak = onSpeakText
                )
            }

            Spacer(modifier = Modifier.height(18.dp))

            currentSection.fields.forEach { field ->
                val currentValue = response.answers[field.id] ?: field.defaultValue
                val fieldError = if (showInlineErrors) {
                    SurveyValidator.validateField(field, response)
                } else {
                    null
                }
                val matchingAttachment = response.attachmentItems.firstOrNull { it.fieldId == field.id }

                FormFieldWidget(
                    field = field,
                    currentValue = currentValue,
                    attachment = matchingAttachment,
                    fieldError = fieldError,
                    isLargeText = isLargeText,
                    mediaStorage = mediaStorage,
                    onValueChange = { newVal -> onUpdateAnswer(field.id, newVal) },
                    onAttachCapturedPhoto = { file -> onAttachCapturedPhoto(field.id, file) },
                    onAttachGalleryImage = { uri -> onAttachGalleryImage(field.id, uri) },
                    onAttachAudioRecording = { file, dur -> onAttachAudioRecording(field.id, file, dur) },
                    onAttachSignatureBitmap = { bmp -> onAttachSignatureBitmap(field.id, bmp) },
                    onRemoveAttachment = { att -> onRemoveAttachment(att) },
                    onShowMessage = onShowMessage,
                    onSpeakText = onSpeakText
                )
                Spacer(modifier = Modifier.height(20.dp))
            }
        }

        Surface(
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 8.dp
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (currentSectionIndex > 0) {
                    OutlinedButton(
                        onClick = {
                            validationMessage = null
                            onPrevSection()
                        },
                        modifier = Modifier
                            .weight(1f)
                            .height(56.dp),
                        shape = RoundedCornerShape(16.dp)
                    ) {
                        Icon(imageVector = Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Previous", fontSize = 16.sp, fontWeight = FontWeight.Bold)
                    }
                }

                val isLastSection = currentSectionIndex == totalSections - 1

                AccessibleBigButton(
                    text = if (isLastSection) "Submit Survey" else "Next Section",
                    onClick = {
                        if (isLastSection) {
                            showInlineErrors = true
                            validationMessage = onSubmitSurvey()
                        } else {
                            val sectionErrors = SurveyValidator.validateSection(currentSection, response)
                            if (sectionErrors.isNotEmpty()) {
                                showInlineErrors = true
                                validationMessage = sectionErrors.first().message
                            } else {
                                showInlineErrors = false
                                validationMessage = null
                                onNextSection()
                            }
                        }
                    },
                    icon = if (isLastSection) Icons.Default.Check else Icons.AutoMirrored.Filled.ArrowForward,
                    containerColor = if (isLastSection) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.primary,
                    contentColor = if (isLastSection) MaterialTheme.colorScheme.onTertiary else MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier.weight(1.5f),
                    isLargeText = isLargeText,
                    minHeight = 56.dp
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun FormFieldWidget(
    field: FormField,
    currentValue: String,
    attachment: AttachmentItem?,
    fieldError: String?,
    isLargeText: Boolean,
    mediaStorage: MediaStorageManager,
    onValueChange: (String) -> Unit,
    onAttachCapturedPhoto: (File) -> Unit,
    onAttachGalleryImage: (Uri) -> Unit,
    onAttachAudioRecording: (File, Long) -> Unit,
    onAttachSignatureBitmap: (Bitmap) -> Unit,
    onRemoveAttachment: (AttachmentItem) -> Unit,
    onShowMessage: (String) -> Unit,
    onSpeakText: (String) -> Unit
) {
    val context = LocalContext.current

    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
        modifier = Modifier
            .fillMaxWidth()
            .then(
                if (fieldError != null) {
                    Modifier.border(2.dp, MaterialTheme.colorScheme.error, RoundedCornerShape(20.dp))
                } else {
                    Modifier
                }
            )
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                    Text(
                        text = field.label,
                        fontSize = if (isLargeText) 18.sp else 16.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (field.isRequired) {
                        Text(" *", color = MaterialTheme.colorScheme.error, fontWeight = FontWeight.Bold)
                    }
                }

                SpeakerPromptButton(textToSpeak = field.label, onSpeak = onSpeakText)
            }

            Spacer(modifier = Modifier.height(10.dp))

            when (field.type) {
                FieldType.TEXT -> {
                    OutlinedTextField(
                        value = currentValue,
                        onValueChange = onValueChange,
                        placeholder = { Text(field.hint.ifEmpty { "Tap here to type answer..." }) },
                        isError = fieldError != null,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp)
                    )
                }

                FieldType.NUMBER -> {
                    OutlinedTextField(
                        value = currentValue,
                        onValueChange = { raw ->
                            val filtered = raw.filter { it.isDigit() || it == '.' || it == '-' }
                            onValueChange(filtered)
                        },
                        placeholder = { Text(field.hint.ifEmpty { "Enter number..." }) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        isError = fieldError != null,
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp)
                    )
                }

                FieldType.DATE_PICKER -> {
                    var showDatePicker by remember { mutableStateOf(false) }
                    OutlinedButton(
                        onClick = { showDatePicker = true },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Icon(Icons.Default.CalendarToday, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = if (currentValue.isNotBlank()) "Selected: $currentValue" else "Select Date",
                            fontWeight = FontWeight.Bold
                        )
                    }

                    if (showDatePicker) {
                        val dateState = rememberDatePickerState()
                        DatePickerDialog(
                            onDismissRequest = { showDatePicker = false },
                            confirmButton = {
                                TextButton(onClick = {
                                    dateState.selectedDateMillis?.let { millis ->
                                        val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply {
                                            timeZone = TimeZone.getTimeZone("UTC")
                                        }
                                        onValueChange(sdf.format(Date(millis)))
                                    }
                                    showDatePicker = false
                                }) {
                                    Text("Select", fontWeight = FontWeight.Bold)
                                }
                            },
                            dismissButton = {
                                TextButton(onClick = { showDatePicker = false }) {
                                    Text("Cancel")
                                }
                            }
                        ) {
                            DatePicker(state = dateState)
                        }
                    }
                }

                FieldType.STEPPER_COUNTER -> {
                    val count = currentValue.toIntOrNull() ?: 0
                    val minBound = field.minValue?.toInt() ?: 0
                    val maxBound = field.maxValue?.toInt() ?: Int.MAX_VALUE
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 8.dp)
                    ) {
                        IconButton(
                            onClick = { if (count > minBound) onValueChange((count - 1).toString()) },
                            modifier = Modifier
                                .size(56.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.primaryContainer)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Remove,
                                contentDescription = "Decrease ${field.label}",
                                tint = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        }

                        Text(
                            text = "$count",
                            fontSize = 32.sp,
                            fontWeight = FontWeight.ExtraBold,
                            modifier = Modifier.padding(horizontal = 32.dp),
                            color = MaterialTheme.colorScheme.primary
                        )

                        IconButton(
                            onClick = { if (count < maxBound) onValueChange((count + 1).toString()) },
                            modifier = Modifier
                                .size(56.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.primaryContainer)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Add,
                                contentDescription = "Increase ${field.label}",
                                tint = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        }
                    }
                }

                FieldType.SINGLE_CHOICE -> {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        field.options.forEach { option ->
                            val isSelected = currentValue == option
                            Surface(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(14.dp))
                                    .clickable { onValueChange(option) }
                                    .border(
                                        width = if (isSelected) 2.dp else 1.dp,
                                        color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline.copy(alpha = 0.5f),
                                        shape = RoundedCornerShape(14.dp)
                                    ),
                                color = if (isSelected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface
                            ) {
                                Row(
                                    modifier = Modifier.padding(16.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = if (isSelected) Icons.Default.Check else Icons.Default.StarOutline,
                                        contentDescription = null,
                                        tint = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f)
                                    )
                                    Spacer(modifier = Modifier.width(12.dp))
                                    Text(
                                        text = option,
                                        fontSize = if (isLargeText) 18.sp else 16.sp,
                                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                        color = if (isSelected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface
                                    )
                                }
                            }
                        }
                    }
                }

                FieldType.MULTI_CHOICE -> {
                    val selectedOptions = currentValue.split("|").filter { it.isNotEmpty() }.toSet()
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        field.options.forEach { option ->
                            val isChecked = selectedOptions.contains(option)
                            Surface(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(14.dp))
                                    .clickable {
                                        val newSet = selectedOptions.toMutableSet()
                                        if (isChecked) newSet.remove(option) else newSet.add(option)
                                        onValueChange(newSet.joinToString("|"))
                                    }
                                    .border(
                                        width = if (isChecked) 2.dp else 1.dp,
                                        color = if (isChecked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline.copy(alpha = 0.5f),
                                        shape = RoundedCornerShape(14.dp)
                                    ),
                                color = if (isChecked) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface
                            ) {
                                Row(
                                    modifier = Modifier.padding(16.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = if (isChecked) Icons.Default.Check else Icons.Default.StarOutline,
                                        contentDescription = null,
                                        tint = if (isChecked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f)
                                    )
                                    Spacer(modifier = Modifier.width(12.dp))
                                    Text(
                                        text = option,
                                        fontSize = if (isLargeText) 18.sp else 16.sp,
                                        fontWeight = if (isChecked) FontWeight.Bold else FontWeight.Normal,
                                        color = if (isChecked) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface
                                    )
                                }
                            }
                        }
                    }
                }

                FieldType.RATING_STARS -> {
                    val rating = currentValue.toIntOrNull() ?: 0
                    Row(
                        horizontalArrangement = Arrangement.Center,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 8.dp)
                    ) {
                        for (i in 1..5) {
                            IconButton(
                                onClick = { onValueChange(i.toString()) },
                                modifier = Modifier.size(48.dp)
                            ) {
                                Icon(
                                    imageVector = if (i <= rating) Icons.Default.Star else Icons.Default.StarOutline,
                                    contentDescription = "Rate $i stars",
                                    tint = if (i <= rating) Color(0xFFFFB300) else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
                                    modifier = Modifier.size(36.dp)
                                )
                            }
                        }
                    }
                }

                FieldType.PHOTO_CAPTURE -> {
                    var pendingPhotoFile by remember { mutableStateOf<File?>(null) }

                    val cameraLauncher = rememberLauncherForActivityResult(
                        ActivityResultContracts.TakePicture()
                    ) { success ->
                        val file = pendingPhotoFile
                        if (success && file != null && file.exists() && file.length() > 0L) {
                            onAttachCapturedPhoto(file)
                        } else {
                            file?.delete()
                        }
                        pendingPhotoFile = null
                    }

                    val cameraPermissionLauncher = rememberLauncherForActivityResult(
                        ActivityResultContracts.RequestPermission()
                    ) { granted ->
                        if (granted) {
                            val file = mediaStorage.createPhotoTargetFile()
                            pendingPhotoFile = file
                            cameraLauncher.launch(mediaStorage.getFileProviderUri(file))
                        } else {
                            onShowMessage("Camera permission is needed to take a photo. You can also choose an existing image.")
                        }
                    }

                    val galleryLauncher = rememberLauncherForActivityResult(
                        ActivityResultContracts.PickVisualMedia()
                    ) { uri ->
                        if (uri != null) onAttachGalleryImage(uri)
                    }

                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        if (attachment != null && attachment.type == AttachmentType.PHOTO) {
                            AttachmentImagePreview(
                                filePath = attachment.filePath,
                                label = "Captured Photo (${attachment.sizeBytes / 1024} KB)",
                                onDelete = { onRemoveAttachment(attachment) }
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(
                                onClick = {
                                    val granted = ContextCompat.checkSelfPermission(
                                        context,
                                        Manifest.permission.CAMERA
                                    ) == PackageManager.PERMISSION_GRANTED
                                    if (granted) {
                                        val file = mediaStorage.createPhotoTargetFile()
                                        pendingPhotoFile = file
                                        cameraLauncher.launch(mediaStorage.getFileProviderUri(file))
                                    } else {
                                        cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
                                    }
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .height(52.dp),
                                shape = RoundedCornerShape(14.dp)
                            ) {
                                Icon(Icons.Default.CameraAlt, contentDescription = null)
                                Spacer(Modifier.width(6.dp))
                                Text("Camera", fontWeight = FontWeight.Bold)
                            }
                            OutlinedButton(
                                onClick = {
                                    galleryLauncher.launch(
                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                    )
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .height(52.dp),
                                shape = RoundedCornerShape(14.dp)
                            ) {
                                Icon(Icons.Default.PhotoLibrary, contentDescription = null)
                                Spacer(Modifier.width(6.dp))
                                Text("Gallery", fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }

                FieldType.VOICE_NOTE -> {
                    var isRecording by remember { mutableStateOf(false) }
                    var isPlaying by remember { mutableStateOf(false) }
                    var elapsedMs by remember { mutableLongStateOf(0L) }
                    var recorder by remember { mutableStateOf<MediaRecorder?>(null) }
                    var activeAudioFile by remember { mutableStateOf<File?>(null) }
                    var player by remember { mutableStateOf<MediaPlayer?>(null) }

                    DisposableEffect(Unit) {
                        onDispose {
                            runCatching { recorder?.stop() }
                            runCatching { recorder?.release() }
                            runCatching { player?.stop() }
                            runCatching { player?.release() }
                        }
                    }

                    LaunchedEffect(isRecording) {
                        if (isRecording) {
                            val start = System.currentTimeMillis()
                            while (isRecording) {
                                elapsedMs = System.currentTimeMillis() - start
                                delay(250)
                            }
                        }
                    }

                    fun startRecording() {
                        val target = mediaStorage.createAudioTargetFile()
                        val rec = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                            MediaRecorder(context)
                        } else {
                            @Suppress("DEPRECATION")
                            MediaRecorder()
                        }
                        runCatching {
                            rec.setAudioSource(MediaRecorder.AudioSource.MIC)
                            rec.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
                            rec.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
                            rec.setAudioEncodingBitRate(96000)
                            rec.setAudioSamplingRate(44100)
                            rec.setOutputFile(target.absolutePath)
                            rec.prepare()
                            rec.start()
                            recorder = rec
                            activeAudioFile = target
                            elapsedMs = 0L
                            isRecording = true
                        }.onFailure {
                            runCatching { rec.release() }
                            target.delete()
                            onShowMessage("Unable to start microphone recording on this device.")
                        }
                    }

                    fun stopRecording() {
                        val rec = recorder
                        val file = activeAudioFile
                        val duration = elapsedMs
                        isRecording = false
                        recorder = null
                        activeAudioFile = null
                        runCatching {
                            rec?.stop()
                            rec?.release()
                        }
                        if (file != null && file.exists() && file.length() > 0L) {
                            onAttachAudioRecording(file, duration)
                        } else {
                            file?.delete()
                        }
                    }

                    val micPermissionLauncher = rememberLauncherForActivityResult(
                        ActivityResultContracts.RequestPermission()
                    ) { granted ->
                        if (granted) {
                            startRecording()
                        } else {
                            onShowMessage("Microphone permission is required to record a voice note.")
                        }
                    }

                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        if (attachment != null && attachment.type == AttachmentType.AUDIO) {
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = MaterialTheme.colorScheme.surface,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        IconButton(onClick = {
                                            if (isPlaying) {
                                                runCatching { player?.stop() }
                                                runCatching { player?.release() }
                                                player = null
                                                isPlaying = false
                                            } else {
                                                val mp = MediaPlayer()
                                                runCatching {
                                                    mp.setDataSource(attachment.filePath)
                                                    mp.prepare()
                                                    mp.setOnCompletionListener {
                                                        isPlaying = false
                                                        mp.release()
                                                        player = null
                                                    }
                                                    mp.start()
                                                    player = mp
                                                    isPlaying = true
                                                }.onFailure {
                                                    mp.release()
                                                    onShowMessage("Unable to play audio clip.")
                                                }
                                            }
                                        }) {
                                            Icon(
                                                imageVector = if (isPlaying) Icons.Default.Stop else Icons.Default.PlayArrow,
                                                contentDescription = if (isPlaying) "Stop playback" else "Play voice note",
                                                tint = MaterialTheme.colorScheme.primary
                                            )
                                        }
                                        Column {
                                            Text("Recorded Voice Note", fontWeight = FontWeight.Bold)
                                            Text(
                                                "${(attachment.durationMs / 1000.0).let { "%.1f".format(it) }}s • ${attachment.sizeBytes / 1024} KB",
                                                fontSize = 12.sp,
                                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
                                            )
                                        }
                                    }
                                    IconButton(onClick = {
                                        runCatching { player?.stop(); player?.release() }
                                        player = null
                                        isPlaying = false
                                        onRemoveAttachment(attachment)
                                    }) {
                                        Icon(Icons.Default.Delete, contentDescription = "Remove voice note", tint = MaterialTheme.colorScheme.error)
                                    }
                                }
                            }
                        }

                        AccessibleBigButton(
                            text = if (isRecording) "Stop Recording (${elapsedMs / 1000}s)" else "Record Voice Note",
                            onClick = {
                                if (isRecording) {
                                    stopRecording()
                                } else {
                                    val granted = ContextCompat.checkSelfPermission(
                                        context,
                                        Manifest.permission.RECORD_AUDIO
                                    ) == PackageManager.PERMISSION_GRANTED
                                    if (granted) {
                                        startRecording()
                                    } else {
                                        micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                    }
                                }
                            },
                            icon = if (isRecording) Icons.Default.Stop else Icons.Default.Mic,
                            containerColor = if (isRecording) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.tertiary,
                            contentColor = if (isRecording) MaterialTheme.colorScheme.onError else MaterialTheme.colorScheme.onTertiary,
                            isLargeText = isLargeText,
                            minHeight = 52.dp
                        )
                    }
                }

                FieldType.SIGNATURE -> {
                    var showSignatureDialog by remember { mutableStateOf(false) }
                    val hasSignature = currentValue == "SIGNED" || attachment?.type == AttachmentType.SIGNATURE

                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        if (attachment != null && attachment.type == AttachmentType.SIGNATURE) {
                            AttachmentImagePreview(
                                filePath = attachment.filePath,
                                label = "Captured Signature",
                                onDelete = { onRemoveAttachment(attachment) }
                            )
                        } else if (hasSignature) {
                            Text(
                                "Signed digitally",
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.tertiary
                            )
                        }

                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(64.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(MaterialTheme.colorScheme.surface)
                                .border(
                                    2.dp,
                                    if (hasSignature) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.outline,
                                    RoundedCornerShape(14.dp)
                                )
                                .clickable { showSignatureDialog = true },
                            contentAlignment = Alignment.Center
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Default.Draw,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = if (hasSignature) "Tap to re-sign" else "Tap here to draw signature",
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }

                    if (showSignatureDialog) {
                        SignaturePadDialog(
                            fieldLabel = field.label,
                            onDismiss = { showSignatureDialog = false },
                            onSaveBitmap = { bmp ->
                                onAttachSignatureBitmap(bmp)
                                showSignatureDialog = false
                            }
                        )
                    }
                }
            }

            fieldError?.let { error ->
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = error,
                    color = MaterialTheme.colorScheme.error,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    }
}

@Composable
private fun AttachmentImagePreview(
    filePath: String,
    label: String,
    onDelete: () -> Unit
) {
    val bitmap = remember(filePath) {
        runCatching { BitmapFactory.decodeFile(filePath)?.asImageBitmap() }.getOrNull()
    }
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surface,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(label, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                IconButton(onClick = onDelete) {
                    Icon(
                        imageVector = Icons.Default.Delete,
                        contentDescription = "Remove attachment",
                        tint = MaterialTheme.colorScheme.error
                    )
                }
            }
            if (bitmap != null) {
                Image(
                    bitmap = bitmap,
                    contentDescription = label,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(140.dp)
                        .clip(RoundedCornerShape(10.dp))
                )
            }
        }
    }
}
