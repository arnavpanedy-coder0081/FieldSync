package com.example.fieldsync

import com.example.fieldsync.data.models.FieldType
import com.example.fieldsync.data.models.FormField
import com.example.fieldsync.data.models.FormSection
import com.example.fieldsync.data.models.SurveyForm
import com.example.fieldsync.data.models.SurveyResponse
import com.example.fieldsync.data.models.SurveyValidator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SurveyValidatorTest {
    private val requiredName = FormField(
        id = "name",
        label = "Site name",
        type = FieldType.TEXT,
        isRequired = true
    )
    private val requiredCount = FormField(
        id = "count",
        label = "Plant count",
        type = FieldType.NUMBER,
        isRequired = true
    )
    private val form = SurveyForm(
        id = "field-check",
        title = "Field check",
        category = "Field work",
        description = "A test form",
        sections = listOf(FormSection("details", "Details", fields = listOf(requiredName, requiredCount)))
    )

    @Test
    fun missingRequiredFieldsAreReturnedInFormOrder() {
        val response = SurveyResponse(formId = form.id, formTitle = form.title)

        assertEquals(listOf(requiredName, requiredCount), SurveyValidator.missingRequiredFields(form, response))
    }

    @Test
    fun validRequiredAnswersAllowSubmission() {
        val response = SurveyResponse(
            formId = form.id,
            formTitle = form.title,
            answers = mapOf("name" to "North plot", "count" to "14")
        )

        assertTrue(SurveyValidator.missingRequiredFields(form, response).isEmpty())
    }

    @Test
    fun nonNumericValueDoesNotSatisfyRequiredNumber() {
        val response = SurveyResponse(
            formId = form.id,
            formTitle = form.title,
            answers = mapOf("name" to "North plot", "count" to "many")
        )

        assertEquals(listOf(requiredCount), SurveyValidator.missingRequiredFields(form, response))
    }
}
