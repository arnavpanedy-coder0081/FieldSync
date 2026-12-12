package com.example.fieldsync.data.models

import org.json.JSONArray
import org.json.JSONObject

/**
 * Deterministic JSON serialization for form schemas, answer maps, and attachment lists.
 * Uses org.json directly so release R8 optimization requires zero reflection keep rules.
 */
object FormSerialization {

    fun sectionsToJson(sections: List<FormSection>): String {
        val array = JSONArray()
        sections.forEach { section ->
            val fieldsArray = JSONArray()
            section.fields.forEach { field ->
                val optionsArray = JSONArray()
                field.options.forEach { optionsArray.put(it) }
                fieldsArray.put(
                    JSONObject().apply {
                        put("id", field.id)
                        put("label", field.label)
                        put("hint", field.hint)
                        put("type", field.type.name)
                        put("isRequired", field.isRequired)
                        put("options", optionsArray)
                        put("defaultValue", field.defaultValue)
                        put("iconName", field.iconName)
                        field.minValue?.let { put("minValue", it) }
                        field.maxValue?.let { put("maxValue", it) }
                        field.maxLength?.let { put("maxLength", it) }
                        field.pattern?.let { put("pattern", it) }
                    }
                )
            }
            array.put(
                JSONObject().apply {
                    put("id", section.id)
                    put("title", section.title)
                    put("description", section.description)
                    put("fields", fieldsArray)
                }
            )
        }
        return array.toString()
    }

    fun sectionsFromJson(json: String): List<FormSection> {
        if (json.isBlank()) return emptyList()
        val array = JSONArray(json)
        val sections = mutableListOf<FormSection>()
        for (i in 0 until array.length()) {
            val secObj = array.getJSONObject(i)
            val fieldsArray = secObj.optJSONArray("fields") ?: JSONArray()
            val fields = mutableListOf<FormField>()
            for (j in 0 until fieldsArray.length()) {
                val fObj = fieldsArray.getJSONObject(j)
                val optionsArray = fObj.optJSONArray("options") ?: JSONArray()
                val options = buildList {
                    for (k in 0 until optionsArray.length()) {
                        add(optionsArray.getString(k))
                    }
                }
                val type = runCatching {
                    FieldType.valueOf(fObj.optString("type", FieldType.TEXT.name))
                }.getOrDefault(FieldType.TEXT)

                fields.add(
                    FormField(
                        id = fObj.getString("id"),
                        label = fObj.getString("label"),
                        hint = fObj.optString("hint", ""),
                        type = type,
                        isRequired = fObj.optBoolean("isRequired", false),
                        options = options,
                        defaultValue = fObj.optString("defaultValue", ""),
                        iconName = fObj.optString("iconName", "edit"),
                        minValue = if (fObj.has("minValue") && !fObj.isNull("minValue")) fObj.getDouble("minValue") else null,
                        maxValue = if (fObj.has("maxValue") && !fObj.isNull("maxValue")) fObj.getDouble("maxValue") else null,
                        maxLength = if (fObj.has("maxLength") && !fObj.isNull("maxLength")) fObj.getInt("maxLength") else null,
                        pattern = if (fObj.has("pattern") && !fObj.isNull("pattern")) fObj.getString("pattern") else null
                    )
                )
            }
            sections.add(
                FormSection(
                    id = secObj.getString("id"),
                    title = secObj.getString("title"),
                    description = secObj.optString("description", ""),
                    fields = fields
                )
            )
        }
        return sections
    }

    fun answersToJson(answers: Map<String, String>): String {
        val obj = JSONObject()
        answers.toSortedMap().forEach { (k, v) -> obj.put(k, v) }
        return obj.toString()
    }

    fun answersFromJson(json: String): Map<String, String> {
        if (json.isBlank()) return emptyMap()
        val obj = JSONObject(json)
        val map = linkedMapOf<String, String>()
        obj.keys().forEach { key ->
            map[key] = obj.optString(key, "")
        }
        return map
    }

    fun stringListToJson(items: List<String>): String {
        val array = JSONArray()
        items.forEach { array.put(it) }
        return array.toString()
    }

    fun stringListFromJson(json: String): List<String> {
        if (json.isBlank()) return emptyList()
        val array = JSONArray(json)
        return buildList {
            for (i in 0 until array.length()) {
                add(array.getString(i))
            }
        }
    }
}
