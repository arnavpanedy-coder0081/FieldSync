package com.example.fieldsync.ui.screens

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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Draw
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarOutline
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.fieldsync.data.models.FieldType
import com.example.fieldsync.data.models.FormField
import com.example.fieldsync.data.models.SurveyForm
import com.example.fieldsync.data.models.SurveyResponse
import com.example.fieldsync.data.models.SurveyValidator
import com.example.fieldsync.ui.components.AccessibleBigButton
import com.example.fieldsync.ui.components.SpeakerPromptButton

@Composable
fun SurveyFormScreen(
    form: SurveyForm,
    response: SurveyResponse,
    currentSectionIndex: Int,
    isLargeText: Boolean,
    onUpdateAnswer: (fieldId: String, value: String) -> Unit,
    onNextSection: () -> Boolean,
    onPrevSection: () -> Boolean,
    onSaveDraft: () -> Unit,
    onSubmitSurvey: () -> String?,
    onSpeakText: (String) -> Unit
) {
    var validationMessage by remember(response.recordId) { mutableStateOf<String?>(null) }
    val currentSection = form.sections.getOrNull(currentSectionIndex) ?: form.sections.first()
    val totalSections = form.sections.size
    val progress = (currentSectionIndex + 1).toFloat() / totalSections

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        // Top Wizard Bar
        Surface(
            color = MaterialTheme.colorScheme.surfaceVariant,
            tonalElevation = 3.dp
        ) {
            Column(modifier = Modifier.fillMaxWidth().padding(12.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = onSaveDraft) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = "Back & Save",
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

                // Progress Bar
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

        // Section Content
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(16.dp)
                .verticalScroll(rememberScrollState())
        ) {
            validationMessage?.let { message ->
                Text(
                    text = message,
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(bottom = 12.dp)
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = currentSection.title,
                        fontSize = if (isLargeText) 24.sp else 22.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    if (currentSection.description.isNotEmpty()) {
                        Text(
                            text = currentSection.description,
                            fontSize = if (isLargeText) 16.sp else 14.sp,
                            color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.7f)
                        )
                    }
                }

                SpeakerPromptButton(
                    textToSpeak = "${currentSection.title}. ${currentSection.description}",
                    onSpeak = onSpeakText
                )
            }

            Spacer(modifier = Modifier.height(20.dp))

            // Render Form Fields
            currentSection.fields.forEach { field ->
                val currentValue = response.answers[field.id] ?: field.defaultValue
                FormFieldWidget(
                    field = field,
                    currentValue = currentValue,
                    isLargeText = isLargeText,
                    onValueChange = { newVal -> onUpdateAnswer(field.id, newVal) },
                    onSpeakText = onSpeakText
                )
                Spacer(modifier = Modifier.height(24.dp))
            }
        }

        // Bottom Wizard Navigation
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
                        onClick = { onPrevSection() },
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
                    text = if (isLastSection) "✓ Submit Survey" else "Next Section",
                    onClick = {
                        if (isLastSection) {
                            validationMessage = onSubmitSurvey()
                        } else {
                            val missing = SurveyValidator.missingRequiredFields(currentSection, response)
                            if (missing.isNotEmpty()) {
                                validationMessage = "Complete the required field: ${missing.first().label}"
                            } else {
                                validationMessage = null
                                onNextSection()
                            }
                        }
                    },
                    icon = if (isLastSection) Icons.Default.Check else Icons.AutoMirrored.Filled.ArrowForward,
                    containerColor = if (isLastSection) Color(0xFF2E7D32) else MaterialTheme.colorScheme.primary,
                    modifier = Modifier.weight(1.5f),
                    isLargeText = isLargeText,
                    minHeight = 56.dp
                )
            }
        }
    }
}

@Composable
private fun FormFieldWidget(
    field: FormField,
    currentValue: String,
    isLargeText: Boolean,
    onValueChange: (String) -> Unit,
    onSpeakText: (String) -> Unit
) {
    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            // Label & Voice Prompt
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
                        Text(" *", color = Color.Red, fontWeight = FontWeight.Bold)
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
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp)
                    )
                }

                FieldType.STEPPER_COUNTER -> {
                    val count = currentValue.toIntOrNull() ?: 0
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center,
                        modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp)
                    ) {
                        IconButton(
                            onClick = { if (count > 0) onValueChange((count - 1).toString()) },
                            modifier = Modifier
                                .size(56.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.primaryContainer)
                        ) {
                            Icon(imageVector = Icons.Default.Remove, contentDescription = "Decrease", tint = MaterialTheme.colorScheme.onPrimaryContainer)
                        }

                        Text(
                            text = "$count",
                            fontSize = 32.sp,
                            fontWeight = FontWeight.ExtraBold,
                            modifier = Modifier.padding(horizontal = 32.dp),
                            color = MaterialTheme.colorScheme.primary
                        )

                        IconButton(
                            onClick = { onValueChange((count + 1).toString()) },
                            modifier = Modifier
                                .size(56.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.primaryContainer)
                        ) {
                            Icon(imageVector = Icons.Default.Add, contentDescription = "Increase", tint = MaterialTheme.colorScheme.onPrimaryContainer)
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
                                        width = if (isSelected) 3.dp else 1.dp,
                                        color = if (isSelected) MaterialTheme.colorScheme.primary else Color.LightGray,
                                        shape = RoundedCornerShape(14.dp)
                                    ),
                                color = if (isSelected) MaterialTheme.colorScheme.primaryContainer else Color.White
                            ) {
                                Row(
                                    modifier = Modifier.padding(16.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = if (isSelected) Icons.Default.Check else Icons.Default.StarOutline,
                                        contentDescription = null,
                                        tint = if (isSelected) MaterialTheme.colorScheme.primary else Color.Gray
                                    )
                                    Spacer(modifier = Modifier.width(12.dp))
                                    Text(
                                        text = option,
                                        fontSize = if (isLargeText) 18.sp else 16.sp,
                                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                        color = if (isSelected) MaterialTheme.colorScheme.onPrimaryContainer else Color.Black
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
                                        width = if (isChecked) 3.dp else 1.dp,
                                        color = if (isChecked) MaterialTheme.colorScheme.primary else Color.LightGray,
                                        shape = RoundedCornerShape(14.dp)
                                    ),
                                color = if (isChecked) MaterialTheme.colorScheme.primaryContainer else Color.White
                            ) {
                                Row(
                                    modifier = Modifier.padding(16.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = if (isChecked) Icons.Default.Check else Icons.Default.StarOutline,
                                        contentDescription = null,
                                        tint = if (isChecked) MaterialTheme.colorScheme.primary else Color.Gray
                                    )
                                    Spacer(modifier = Modifier.width(12.dp))
                                    Text(
                                        text = option,
                                        fontSize = if (isLargeText) 18.sp else 16.sp,
                                        fontWeight = if (isChecked) FontWeight.Bold else FontWeight.Normal,
                                        color = if (isChecked) MaterialTheme.colorScheme.onPrimaryContainer else Color.Black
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
                        modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp)
                    ) {
                        for (i in 1..5) {
                            IconButton(
                                onClick = { onValueChange(i.toString()) },
                                modifier = Modifier.size(48.dp)
                            ) {
                                Icon(
                                    imageVector = if (i <= rating) Icons.Default.Star else Icons.Default.StarOutline,
                                    contentDescription = "Star $i",
                                    tint = if (i <= rating) Color(0xFFFFB300) else Color.Gray,
                                    modifier = Modifier.size(36.dp)
                                )
                            }
                        }
                    }
                }

                FieldType.PHOTO_CAPTURE -> {
                    Column {
                        AccessibleBigButton(
                            text = "Photo capture is not available in this build",
                            onClick = {},
                            icon = Icons.Default.CameraAlt,
                            containerColor = MaterialTheme.colorScheme.secondary,
                            isLargeText = isLargeText,
                            enabled = false
                        )

                    }
                }

                FieldType.VOICE_NOTE -> {
                    Column {
                        AccessibleBigButton(
                            text = "Voice recording is not available in this build",
                            onClick = {},
                            icon = Icons.Default.Mic,
                            containerColor = MaterialTheme.colorScheme.tertiary,
                            isLargeText = isLargeText,
                            enabled = false
                        )
                    }
                }

                FieldType.SIGNATURE -> {
                    val hasSignature = currentValue == "SIGNED"
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(100.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(Color.White)
                                .border(2.dp, if (hasSignature) Color(0xFF2E7D32) else Color.Gray, RoundedCornerShape(14.dp))
                                .clickable { onValueChange("SIGNED") },
                            contentAlignment = Alignment.Center
                        ) {
                            if (hasSignature) {
                                Text("✍️ Signed Digitally ✓", fontSize = 20.sp, fontWeight = FontWeight.Bold, color = Color(0xFF2E7D32))
                            } else {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(imageVector = Icons.Default.Draw, contentDescription = null, tint = Color.Gray)
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text("Tap here to sign with finger", fontSize = 16.sp, color = Color.Gray)
                                }
                            }
                        }
                    }
                }

                else -> {
                    OutlinedTextField(
                        value = currentValue,
                        onValueChange = onValueChange,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }
    }
}
