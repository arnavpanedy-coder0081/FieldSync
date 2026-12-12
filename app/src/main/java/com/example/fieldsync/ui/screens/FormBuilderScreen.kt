package com.example.fieldsync.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Save
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.fieldsync.data.models.FieldType
import com.example.fieldsync.data.models.FormField
import com.example.fieldsync.data.models.FormSection
import com.example.fieldsync.data.models.SurveyForm
import com.example.fieldsync.ui.components.AccessibleBigButton
import java.util.UUID

private data class EditableFieldState(
    val id: String,
    val label: String,
    val hint: String,
    val type: FieldType,
    val isRequired: Boolean,
    val optionsText: String,
    val minValueText: String,
    val maxValueText: String
)

private data class EditableSectionState(
    val id: String,
    val title: String,
    val description: String,
    val fields: List<EditableFieldState>
)

@Composable
fun FormBuilderScreen(
    initialForm: SurveyForm?,
    isLargeText: Boolean,
    onSaveForm: (SurveyForm, (Result<SurveyForm>) -> Unit) -> Unit,
    onCancel: () -> Unit
) {
    BackHandler { onCancel() }

    val isCustomEdit = initialForm != null && !initialForm.isBuiltIn
    var title by remember {
        mutableStateOf(
            when {
                initialForm == null -> ""
                initialForm.isBuiltIn -> "${initialForm.title} (Custom)"
                else -> initialForm.title
            }
        )
    }
    var category by remember { mutableStateOf(initialForm?.category ?: "Field Operations") }
    var description by remember { mutableStateOf(initialForm?.description ?: "") }
    var estimatedMinutes by remember { mutableStateOf((initialForm?.estimatedMinutes ?: 5).toString()) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    val sections = remember {
        mutableStateListOf<EditableSectionState>().apply {
            if (initialForm != null) {
                initialForm.sections.forEach { sec ->
                    add(
                        EditableSectionState(
                            id = if (isCustomEdit) sec.id else "sec_${UUID.randomUUID().toString().take(6)}",
                            title = sec.title,
                            description = sec.description,
                            fields = sec.fields.map { f ->
                                EditableFieldState(
                                    id = if (isCustomEdit) f.id else "f_${UUID.randomUUID().toString().take(6)}",
                                    label = f.label,
                                    hint = f.hint,
                                    type = f.type,
                                    isRequired = f.isRequired,
                                    optionsText = f.options.joinToString(", "),
                                    minValueText = f.minValue?.toString().orEmpty(),
                                    maxValueText = f.maxValue?.toString().orEmpty()
                                )
                            }
                        )
                    )
                }
            } else {
                add(
                    EditableSectionState(
                        id = "sec_${UUID.randomUUID().toString().take(6)}",
                        title = "1. General Details",
                        description = "",
                        fields = listOf(
                            EditableFieldState(
                                id = "f_${UUID.randomUUID().toString().take(6)}",
                                label = "Site Name",
                                hint = "Enter site identifier",
                                type = FieldType.TEXT,
                                isRequired = true,
                                optionsText = "",
                                minValueText = "",
                                maxValueText = ""
                            )
                        )
                    )
                )
            }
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
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onCancel) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                    Text(
                        text = if (isCustomEdit) "Edit Form Template" else "Form Builder",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.ExtraBold
                    )
                }
                Button(
                    onClick = {
                        val built = SurveyForm(
                            id = if (isCustomEdit) initialForm!!.id else "",
                            title = title.trim(),
                            category = category.trim(),
                            description = description.trim(),
                            version = if (isCustomEdit) initialForm!!.version else 1,
                            estimatedMinutes = estimatedMinutes.toIntOrNull()?.coerceIn(1, 120) ?: 5,
                            isBuiltIn = false,
                            sections = sections.map { sec ->
                                FormSection(
                                    id = sec.id,
                                    title = sec.title.trim(),
                                    description = sec.description.trim(),
                                    fields = sec.fields.map { f ->
                                        FormField(
                                            id = f.id,
                                            label = f.label.trim(),
                                            hint = f.hint.trim(),
                                            type = f.type,
                                            isRequired = f.isRequired,
                                            options = f.optionsText.split(",").map { it.trim() }.filter { it.isNotEmpty() },
                                            minValue = f.minValueText.toDoubleOrNull(),
                                            maxValue = f.maxValueText.toDoubleOrNull()
                                        )
                                    }
                                )
                            }
                        )
                        onSaveForm(built) { result ->
                            result.onSuccess { onCancel() }
                                .onFailure { err -> errorMessage = err.message ?: "Invalid form definition." }
                        }
                    },
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Icon(Icons.Default.Save, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text("Save Form", fontWeight = FontWeight.Bold)
                }
            }
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(16.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            errorMessage?.let { msg ->
                Surface(
                    color = MaterialTheme.colorScheme.errorContainer,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = msg,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }

            OutlinedTextField(
                value = title,
                onValueChange = { title = it },
                label = { Text("Form Title *") },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true
            )

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = category,
                    onValueChange = { category = it },
                    label = { Text("Category *") },
                    modifier = Modifier.weight(1.4f),
                    singleLine = true
                )
                OutlinedTextField(
                    value = estimatedMinutes,
                    onValueChange = { estimatedMinutes = it.filter { ch -> ch.isDigit() } },
                    label = { Text("Est. Min") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.weight(0.7f),
                    singleLine = true
                )
            }

            OutlinedTextField(
                value = description,
                onValueChange = { description = it },
                label = { Text("Description") },
                modifier = Modifier.fillMaxWidth()
            )

            sections.forEachIndexed { sIndex, section ->
                Card(
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Section ${sIndex + 1}",
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 16.sp,
                                color = MaterialTheme.colorScheme.primary
                            )
                            if (sections.size > 1) {
                                IconButton(onClick = { sections.removeAt(sIndex) }) {
                                    Icon(Icons.Default.Delete, contentDescription = "Remove Section", tint = MaterialTheme.colorScheme.error)
                                }
                            }
                        }

                        OutlinedTextField(
                            value = section.title,
                            onValueChange = { newVal ->
                                sections[sIndex] = section.copy(title = newVal)
                            },
                            label = { Text("Section Title *") },
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = true
                        )

                        section.fields.forEachIndexed { fIndex, field ->
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = MaterialTheme.colorScheme.surface,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = "Field ${fIndex + 1}",
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                        if (section.fields.size > 1) {
                                            IconButton(onClick = {
                                                val mutable = section.fields.toMutableList()
                                                mutable.removeAt(fIndex)
                                                sections[sIndex] = section.copy(fields = mutable)
                                            }) {
                                                Icon(Icons.Default.Delete, contentDescription = "Remove Field", tint = MaterialTheme.colorScheme.error)
                                            }
                                        }
                                    }

                                    OutlinedTextField(
                                        value = field.label,
                                        onValueChange = { label ->
                                            val mutable = section.fields.toMutableList()
                                            mutable[fIndex] = field.copy(label = label)
                                            sections[sIndex] = section.copy(fields = mutable)
                                        },
                                        label = { Text("Question Label *") },
                                        modifier = Modifier.fillMaxWidth(),
                                        singleLine = true
                                    )

                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .horizontalScroll(rememberScrollState()),
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        FieldType.entries.forEach { ft ->
                                            FilterChip(
                                                selected = field.type == ft,
                                                onClick = {
                                                    val mutable = section.fields.toMutableList()
                                                    mutable[fIndex] = field.copy(type = ft)
                                                    sections[sIndex] = section.copy(fields = mutable)
                                                },
                                                label = { Text(ft.displayName, fontSize = 11.sp) }
                                            )
                                        }
                                    }

                                    if (field.type == FieldType.SINGLE_CHOICE || field.type == FieldType.MULTI_CHOICE) {
                                        OutlinedTextField(
                                            value = field.optionsText,
                                            onValueChange = { opts ->
                                                val mutable = section.fields.toMutableList()
                                                mutable[fIndex] = field.copy(optionsText = opts)
                                                sections[sIndex] = section.copy(fields = mutable)
                                            },
                                            label = { Text("Options (comma-separated) *") },
                                            placeholder = { Text("Good, Fair, Needs Repair") },
                                            modifier = Modifier.fillMaxWidth()
                                        )
                                    }

                                    if (field.type == FieldType.NUMBER || field.type == FieldType.STEPPER_COUNTER) {
                                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            OutlinedTextField(
                                                value = field.minValueText,
                                                onValueChange = { minVal ->
                                                    val mutable = section.fields.toMutableList()
                                                    mutable[fIndex] = field.copy(minValueText = minVal)
                                                    sections[sIndex] = section.copy(fields = mutable)
                                                },
                                                label = { Text("Min") },
                                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                                modifier = Modifier.weight(1f),
                                                singleLine = true
                                            )
                                            OutlinedTextField(
                                                value = field.maxValueText,
                                                onValueChange = { maxVal ->
                                                    val mutable = section.fields.toMutableList()
                                                    mutable[fIndex] = field.copy(maxValueText = maxVal)
                                                    sections[sIndex] = section.copy(fields = mutable)
                                                },
                                                label = { Text("Max") },
                                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                                modifier = Modifier.weight(1f),
                                                singleLine = true
                                            )
                                        }
                                    }

                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text("Required field", fontWeight = FontWeight.SemiBold)
                                        Switch(
                                            checked = field.isRequired,
                                            onCheckedChange = { req ->
                                                val mutable = section.fields.toMutableList()
                                                mutable[fIndex] = field.copy(isRequired = req)
                                                sections[sIndex] = section.copy(fields = mutable)
                                            }
                                        )
                                    }
                                }
                            }
                        }

                        OutlinedButton(
                            onClick = {
                                val mutable = section.fields.toMutableList()
                                mutable.add(
                                    EditableFieldState(
                                        id = "f_${UUID.randomUUID().toString().take(6)}",
                                        label = "",
                                        hint = "",
                                        type = FieldType.TEXT,
                                        isRequired = false,
                                        optionsText = "",
                                        minValueText = "",
                                        maxValueText = ""
                                    )
                                )
                                sections[sIndex] = section.copy(fields = mutable)
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Default.Add, contentDescription = null)
                            Spacer(Modifier.width(6.dp))
                            Text("Add Field to Section")
                        }
                    }
                }
            }

            AccessibleBigButton(
                text = "Add New Section",
                onClick = {
                    sections.add(
                        EditableSectionState(
                            id = "sec_${UUID.randomUUID().toString().take(6)}",
                            title = "${sections.size + 1}. New Section",
                            description = "",
                            fields = listOf(
                                EditableFieldState(
                                    id = "f_${UUID.randomUUID().toString().take(6)}",
                                    label = "",
                                    hint = "",
                                    type = FieldType.TEXT,
                                    isRequired = false,
                                    optionsText = "",
                                    minValueText = "",
                                    maxValueText = ""
                                )
                            )
                        )
                    )
                },
                icon = Icons.Default.Add,
                containerColor = MaterialTheme.colorScheme.secondary,
                contentColor = MaterialTheme.colorScheme.onSecondary,
                isLargeText = isLargeText
            )

            Spacer(Modifier.height(24.dp))
        }
    }
}
