package com.example.fieldsync.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Assignment
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.fieldsync.data.models.SurveyForm
import com.example.fieldsync.ui.components.AccessibleCard
import com.example.fieldsync.ui.components.SpeakerPromptButton

@Composable
fun SurveysScreen(
    forms: List<SurveyForm>,
    isLargeText: Boolean,
    onStartSurvey: (SurveyForm) -> Unit,
    onSpeakText: (String) -> Unit
) {
    var searchQuery by remember { mutableStateOf("") }

    val filteredForms = forms.filter {
        it.title.contains(searchQuery, ignoreCase = true) ||
        it.category.contains(searchQuery, ignoreCase = true)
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
            Text(
                text = "Assigned Surveys",
                style = if (isLargeText) MaterialTheme.typography.headlineLarge else MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.ExtraBold,
                modifier = Modifier.weight(1f)
            )
            SpeakerPromptButton(
                textToSpeak = "These are your assigned field forms. Tap any form to begin collecting data.",
                onSpeak = onSpeakText
            )
        }

        Spacer(modifier = Modifier.height(12.dp))

        // Large Search Input
        OutlinedTextField(
            value = searchQuery,
            onValueChange = { searchQuery = it },
            modifier = Modifier.fillMaxWidth(),
            placeholder = { Text("Search survey by name or category...") },
            leadingIcon = { Icon(imageVector = Icons.Default.Search, contentDescription = null) },
            shape = RoundedCornerShape(16.dp),
            singleLine = true
        )

        Spacer(modifier = Modifier.height(16.dp))

        LazyColumn(modifier = Modifier.fillMaxSize()) {
            items(filteredForms) { form ->
                val questionCount = form.sections.sumOf { it.fields.size }
                AccessibleCard(
                    title = form.title,
                    subtitle = "${form.description}\nAbout ${form.estimatedMinutes} min • $questionCount questions",
                    badgeText = "Start survey",
                    badgeColor = MaterialTheme.colorScheme.primary,
                    onClick = { onStartSurvey(form) },
                    icon = Icons.AutoMirrored.Filled.Assignment,
                    isLargeText = isLargeText
                )
            }
        }
    }
}
