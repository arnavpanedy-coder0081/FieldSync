package com.example.fieldsync.data.models

data class FieldValidationError(
    val fieldId: String,
    val label: String,
    val message: String
)

object SurveyValidator {

    private val isoDateRegex = Regex("""^\d{4}-\d{2}-\d{2}$""")

    fun missingRequiredFields(form: SurveyForm, response: SurveyResponse): List<FormField> =
        form.sections.flatMap { it.fields }.filter { field -> field.isRequired && !hasAnswer(field, response) }

    fun missingRequiredFields(section: FormSection, response: SurveyResponse): List<FormField> =
        section.fields.filter { field -> field.isRequired && !hasAnswer(field, response) }

    fun validateForm(form: SurveyForm, response: SurveyResponse): List<FieldValidationError> =
        form.sections.flatMap { validateSection(it, response) }

    fun validateSection(section: FormSection, response: SurveyResponse): List<FieldValidationError> =
        section.fields.mapNotNull { field ->
            validateField(field, response)?.let { msg ->
                FieldValidationError(fieldId = field.id, label = field.label, message = msg)
            }
        }

    fun validateField(field: FormField, response: SurveyResponse): String? {
        val rawValue = response.answers[field.id] ?: field.defaultValue
        val value = rawValue.trim()

        if (field.isRequired && !hasAnswer(field, response)) {
            return "Required: ${field.label}"
        }

        if (value.isEmpty()) return null

        when (field.type) {
            FieldType.NUMBER -> {
                val parsed = value.toDoubleOrNull()
                    ?: return "${field.label} must be a valid number"
                if (field.minValue != null && parsed < field.minValue) {
                    return "${field.label} must be at least ${formatBound(field.minValue)}"
                }
                if (field.maxValue != null && parsed > field.maxValue) {
                    return "${field.label} must be at most ${formatBound(field.maxValue)}"
                }
            }
            FieldType.STEPPER_COUNTER -> {
                val parsed = value.toIntOrNull()
                    ?: return "${field.label} must be a whole number"
                if (field.minValue != null && parsed < field.minValue) {
                    return "${field.label} must be at least ${field.minValue.toInt()}"
                }
                if (field.maxValue != null && parsed > field.maxValue) {
                    return "${field.label} must be at most ${field.maxValue.toInt()}"
                }
            }
            FieldType.RATING_STARS -> {
                val stars = value.toIntOrNull()
                if (stars == null || stars !in 1..5) {
                    return "${field.label} must be between 1 and 5 stars"
                }
            }
            FieldType.DATE_PICKER -> {
                if (!isoDateRegex.matches(value)) {
                    return "${field.label} must use YYYY-MM-DD format"
                }
            }
            FieldType.TEXT -> {
                if (field.maxLength != null && value.length > field.maxLength) {
                    return "${field.label} exceeds ${field.maxLength} characters"
                }
                if (!field.pattern.isNullOrBlank()) {
                    val regex = runCatching { Regex(field.pattern) }.getOrNull()
                    if (regex != null && !regex.matches(value)) {
                        return "${field.label} format is invalid"
                    }
                }
            }
            else -> Unit
        }
        return null
    }

    fun validateFormTemplate(form: SurveyForm): List<String> {
        val errors = mutableListOf<String>()
        if (form.title.isBlank()) errors += "Form title is required."
        if (form.category.isBlank()) errors += "Form category is required."
        if (form.sections.isEmpty()) errors += "At least one section is required."

        val seenFieldIds = mutableSetOf<String>()
        form.sections.forEachIndexed { sIdx, section ->
            if (section.title.isBlank()) errors += "Section ${sIdx + 1} needs a title."
            if (section.fields.isEmpty()) errors += "Section '${section.title.ifBlank { "#${sIdx + 1}" }}' needs at least one field."
            section.fields.forEachIndexed { fIdx, field ->
                if (field.label.isBlank()) errors += "Field ${fIdx + 1} in '${section.title}' needs a label."
                if (!seenFieldIds.add(field.id)) errors += "Duplicate field ID '${field.id}' found."
                if ((field.type == FieldType.SINGLE_CHOICE || field.type == FieldType.MULTI_CHOICE) &&
                    field.options.none { it.isNotBlank() }
                ) {
                    errors += "Field '${field.label}' requires at least one choice option."
                }
                if (field.minValue != null && field.maxValue != null && field.minValue > field.maxValue) {
                    errors += "Field '${field.label}' min value cannot exceed max value."
                }
            }
        }
        return errors
    }

    private fun hasAnswer(field: FormField, response: SurveyResponse): Boolean {
        val value = response.answers[field.id] ?: field.defaultValue
        return when (field.type) {
            FieldType.NUMBER -> value.trim().toDoubleOrNull() != null
            FieldType.STEPPER_COUNTER -> value.trim().toIntOrNull() != null
            FieldType.RATING_STARS -> (value.trim().toIntOrNull() ?: 0) in 1..5
            FieldType.SIGNATURE -> {
                value == "SIGNED" ||
                    response.attachments.any { it.startsWith("${field.id}:") } ||
                    response.attachmentItems.any { it.fieldId == field.id && it.type == AttachmentType.SIGNATURE }
            }
            FieldType.PHOTO_CAPTURE -> {
                response.attachments.any { it.startsWith("${field.id}:") } ||
                    response.attachmentItems.any { it.fieldId == field.id && it.type == AttachmentType.PHOTO }
            }
            FieldType.VOICE_NOTE -> {
                response.attachments.any { it.startsWith("${field.id}:") } ||
                    response.attachmentItems.any { it.fieldId == field.id && it.type == AttachmentType.AUDIO }
            }
            else -> value.isNotBlank()
        }
    }

    private fun formatBound(value: Double): String =
        if (value % 1.0 == 0.0) value.toLong().toString() else value.toString()
}
