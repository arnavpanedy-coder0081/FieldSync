package com.example.fieldsync.data.models

object SurveyValidator {
    fun missingRequiredFields(form: SurveyForm, response: SurveyResponse): List<FormField> =
        form.sections.flatMap { it.fields }.filter { field -> field.isRequired && !hasAnswer(field, response) }

    fun missingRequiredFields(section: FormSection, response: SurveyResponse): List<FormField> =
        section.fields.filter { field -> field.isRequired && !hasAnswer(field, response) }

    private fun hasAnswer(field: FormField, response: SurveyResponse): Boolean {
        val value = response.answers[field.id] ?: field.defaultValue
        return when (field.type) {
            FieldType.NUMBER -> value.toDoubleOrNull() != null
            FieldType.STEPPER_COUNTER -> value.toIntOrNull() != null
            FieldType.SIGNATURE -> value == "SIGNED"
            FieldType.PHOTO_CAPTURE, FieldType.VOICE_NOTE ->
                response.attachments.any { it.startsWith("${field.id}:") }
            else -> value.isNotBlank()
        }
    }
}
