package dev.betterrail.mobile

import org.json.JSONArray
import org.json.JSONObject

internal data class Ask(val id: String, val questions: List<Question>)
internal data class Question(val header: String, val text: String, val multi: Boolean,
    val preview: String, val options: List<Choice>)
internal data class Choice(val label: String, val description: String, val recommendation: String, val preview: String)

private fun JSONObject.previewText() = listOf(optString("preview"), optString("previewBefore"),
    optString("previewFile")).filter { it.isNotBlank() }.joinToString("\n")

internal fun readAsk(page: JSONObject, callId: String?): Ask? {
    val ask = page.optJSONObject("ask") ?: return null
    if (callId.isNullOrBlank() || ask.optString("toolCallId") != callId) return null
    val questions = ask.getJSONArray("questions").rows().map { q ->
        Question(q.optString("header"), q.getString("question"), q.optBoolean("multiSelect"),
            q.previewText(), q.getJSONArray("options").rows().map {
                Choice(it.getString("label"), it.optString("description"),
                    it.optString("recommendedReason"), it.previewText())
            })
    }
    return if (questions.isEmpty()) null else Ask(callId, questions)
}

internal data class Pick(val selected: List<Int> = emptyList(), val custom: String = "",
    val notes: String = "", val reason: String = "") {
    fun valid(q: Question) = when {
        reason.isNotEmpty() -> selected.isEmpty() && custom.isBlank()
        q.multi -> selected.isNotEmpty() || custom.isNotBlank()
        else -> selected.size == 1 && custom.isBlank() || selected.isEmpty() && custom.isNotBlank()
    }
    fun json() = obj("selected" to JSONArray(selected), "custom" to custom.trim(),
        "notes" to notes.trim(), "reason" to reason)
}
