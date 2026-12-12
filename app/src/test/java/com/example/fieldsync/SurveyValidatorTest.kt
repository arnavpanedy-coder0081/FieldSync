package com.example.fieldsync

import com.example.fieldsync.data.models.AttachmentItem
import com.example.fieldsync.data.models.AttachmentType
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
        isRequired = true,
        minValue = 1.0,
        maxValue = 100.0
    )
    private val requiredDate = FormField(
        id = "date",
        label = "Inspection date",
        type = FieldType.DATE_PICKER,
        isRequired = true
    )
    private val requiredSig = FormField(
        id = "sig",
        label = "Signature",
        type = FieldType.SIGNATURE,
        isRequired = true
    )
    private val requiredPhoto = FormField(
        id = "photo",
        label = "Site photo",
        type = FieldType.PHOTO_CAPTURE,
        isRequired = true
    )

    private val form = SurveyForm(
        id = "field-check",
        title = "Field check",
        category = "Field work",
        description = "A test form",
        sections = listOf(
            FormSection(
                "details",
                "Details",
                fields = listOf(requiredName, requiredCount, requiredDate, requiredSig, requiredPhoto)
            )
        )
    )

    @Test
    fun missingRequiredFieldsAreReturnedInFormOrder() {
        val response = SurveyResponse(formId = form.id, formTitle = form.title)
        assertEquals(
            listOf(requiredName, requiredCount, requiredDate, requiredSig, requiredPhoto),
            SurveyValidator.missingRequiredFields(form, response)
        )
    }

    @Test
    fun validRequiredAnswersAndAttachmentsAllowSubmission() {
        val response = SurveyResponse(
            formId = form.id,
            formTitle = form.title,
            answers = mapOf(
                "name" to "North plot",
                "count" to "14",
                "date" to "2026-12-12",
                "sig" to "SIGNED"
            ),
            attachmentItems = listOf(
                AttachmentItem(
                    recordId = "r1",
                    fieldId = "photo",
                    type = AttachmentType.PHOTO,
                    filePath = "/tmp/photo.jpg",
                    mimeType = "image/jpeg"
                )
            )
        )

        assertTrue(SurveyValidator.validateForm(form, response).isEmpty())
    }

    @Test
    fun outOfRangeNumberFailsValidation() {
        val response = SurveyResponse(
            formId = form.id,
            formTitle = form.title,
            answers = mapOf(
                "name" to "North plot",
                "count" to "150",
                "date" to "2026-12-12",
                "sig" to "SIGNED"
            ),
            attachments = listOf("photo:test.jpg")
        )

        val errors = SurveyValidator.validateForm(form, response)
        assertEquals(1, errors.size)
        assertEquals("count", errors.first().fieldId)
    }

    @Test
    fun invalidDateFormatFailsValidation() {
        val response = SurveyResponse(
            formId = form.id,
            formTitle = form.title,
            answers = mapOf(
                "name" to "North plot",
                "count" to "10",
                "date" to "12/12/2026",
                "sig" to "SIGNED"
            ),
            attachments = listOf("photo:test.jpg")
        )

        val errors = SurveyValidator.validateForm(form, response)
        assertEquals(1, errors.size)
        assertEquals("date", errors.first().fieldId)
    }

    @Test
    fun formBuilderValidationRejectsEmptyOptionsAndDuplicateFieldIds() {
        val invalidForm = SurveyForm(
            id = "custom_1",
            title = "Bad Form",
            category = "Test",
            description = "",
            sections = listOf(
                FormSection(
                    id = "s1",
                    title = "Sec 1",
                    fields = listOf(
                        FormField(id = "dup", label = "Choice", type = FieldType.SINGLE_CHOICE, options = emptyList()),
                        FormField(id = "dup", label = "Text", type = FieldType.TEXT)
                    )
                )
            )
        )

        val templateErrors = SurveyValidator.validateFormTemplate(invalidForm)
        assertTrue(templateErrors.any { it.contains("option") })
        assertTrue(templateErrors.any { it.contains("Duplicate") })
    }
}
