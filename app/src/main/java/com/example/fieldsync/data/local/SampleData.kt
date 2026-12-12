package com.example.fieldsync.data.local

import com.example.fieldsync.data.models.FieldType
import com.example.fieldsync.data.models.FormField
import com.example.fieldsync.data.models.FormSection
import com.example.fieldsync.data.models.SurveyForm

object SampleData {

    val sampleForms = listOf(
        SurveyForm(
            id = "form_crop_inspection",
            title = "Crop health check",
            category = "Agriculture",
            description = "A short check of crop health, soil moisture and pest activity.",
            estimatedMinutes = 3,
            isBuiltIn = true,
            sections = listOf(
                FormSection(
                    id = "sec_plot_info",
                    title = "1. Plot Identification",
                    description = "Where are you inspecting today?",
                    fields = listOf(
                        FormField(
                            id = "f_plot_name",
                            label = "Plot Name or Code",
                            hint = "e.g. North Field - Sector A",
                            type = FieldType.TEXT,
                            isRequired = true
                        ),
                        FormField(
                            id = "f_inspection_date",
                            label = "Inspection Date",
                            hint = "YYYY-MM-DD",
                            type = FieldType.DATE_PICKER,
                            isRequired = false
                        ),
                        FormField(
                            id = "f_crop_type",
                            label = "Select Crop Type",
                            type = FieldType.SINGLE_CHOICE,
                            options = listOf("Wheat", "Corn", "Rice", "Vegetables", "Other"),
                            isRequired = true
                        )
                    )
                ),
                FormSection(
                    id = "sec_crop_health",
                    title = "2. Crop Condition",
                    description = "Rate the growth and check for pests.",
                    fields = listOf(
                        FormField(
                            id = "f_health_rating",
                            label = "Overall Crop Health Star Rating",
                            type = FieldType.RATING_STARS,
                            isRequired = true
                        ),
                        FormField(
                            id = "f_plant_count",
                            label = "Sample Healthy Plants Count",
                            type = FieldType.STEPPER_COUNTER,
                            defaultValue = "10",
                            minValue = 0.0,
                            maxValue = 500.0
                        ),
                        FormField(
                            id = "f_soil_moisture",
                            label = "Soil Moisture (%)",
                            hint = "Enter 0 to 100",
                            type = FieldType.NUMBER,
                            minValue = 0.0,
                            maxValue = 100.0
                        ),
                        FormField(
                            id = "f_pest_check",
                            label = "Pest or Weed Presence",
                            type = FieldType.MULTI_CHOICE,
                            options = listOf("No pests found", "Mild weed growth", "Insects present", "Fungal spots")
                        )
                    )
                ),
                FormSection(
                    id = "sec_evidence",
                    title = "3. Field Media & Notes",
                    description = "Attach field photos, voice notes, or written observations.",
                    fields = listOf(
                        FormField(
                            id = "f_photo",
                            label = "Field photo (optional)",
                            type = FieldType.PHOTO_CAPTURE,
                            isRequired = false
                        ),
                        FormField(
                            id = "f_voice_note",
                            label = "Record Voice Note (Optional)",
                            type = FieldType.VOICE_NOTE
                        ),
                        FormField(
                            id = "f_worker_notes",
                            label = "Additional Simple Notes",
                            hint = "Tap here to type any extra details...",
                            type = FieldType.TEXT
                        )
                    )
                )
            )
        ),
        SurveyForm(
            id = "form_equipment_safety",
            title = "Equipment safety check",
            category = "Safety & Logistics",
            description = "Daily safety check for tractors, trucks, and heavy machinery.",
            estimatedMinutes = 2,
            isBuiltIn = true,
            sections = listOf(
                FormSection(
                    id = "sec_eq_info",
                    title = "1. Vehicle / Machine Info",
                    description = "Choose the machine being checked.",
                    fields = listOf(
                        FormField(
                            id = "f_machine_type",
                            label = "Machine Category",
                            type = FieldType.SINGLE_CHOICE,
                            options = listOf("Tractor", "Delivery truck", "Generator", "Water pump"),
                            isRequired = true
                        ),
                        FormField(
                            id = "f_machine_id",
                            label = "Machine Tag / ID Number",
                            hint = "e.g. TR-204",
                            type = FieldType.TEXT,
                            isRequired = true
                        )
                    )
                ),
                FormSection(
                    id = "sec_safety_checks",
                    title = "2. Safety Verification",
                    description = "Check essential safety items and sign.",
                    fields = listOf(
                        FormField(
                            id = "f_fuel_level",
                            label = "Fuel / Battery Level Rating",
                            type = FieldType.RATING_STARS,
                            isRequired = true
                        ),
                        FormField(
                            id = "f_checks",
                            label = "Passed Inspections",
                            type = FieldType.MULTI_CHOICE,
                            options = listOf("Brakes tested", "Tires checked", "Lights working", "Clean and ready")
                        ),
                        FormField(
                            id = "f_signature",
                            label = "Operator Signature",
                            type = FieldType.SIGNATURE,
                            isRequired = true
                        )
                    )
                )
            )
        ),
        SurveyForm(
            id = "form_community_survey",
            title = "Community asset check",
            category = "Municipal",
            description = "Inspect water points, solar lights, and public facility status.",
            estimatedMinutes = 4,
            isBuiltIn = true,
            sections = listOf(
                FormSection(
                    id = "sec_loc",
                    title = "1. Location & Point Name",
                    description = "Identify the public facility.",
                    fields = listOf(
                        FormField(
                            id = "f_village_name",
                            label = "Village or Sector Name",
                            hint = "e.g. Green Valley Zone 2",
                            type = FieldType.TEXT,
                            isRequired = true
                        ),
                        FormField(
                            id = "f_facility_type",
                            label = "Facility Type",
                            type = FieldType.SINGLE_CHOICE,
                            options = listOf("Water pump", "Solar streetlight", "Community center", "Road sign"),
                            isRequired = true
                        )
                    )
                ),
                FormSection(
                    id = "sec_status",
                    title = "2. Working Condition",
                    description = "Is it functioning properly?",
                    fields = listOf(
                        FormField(
                            id = "f_is_working",
                            label = "Current Status",
                            type = FieldType.SINGLE_CHOICE,
                            options = listOf("Working", "Needs repair", "Not working"),
                            isRequired = true
                        ),
                        FormField(
                            id = "f_satisfaction",
                            label = "Community Rating",
                            type = FieldType.RATING_STARS
                        ),
                        FormField(
                            id = "f_photo_facility",
                            label = "Facility Photo",
                            type = FieldType.PHOTO_CAPTURE
                        )
                    )
                )
            )
        )
    )
}
