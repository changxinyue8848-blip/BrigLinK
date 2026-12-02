package com.bubblelens.app.translate

import org.json.JSONArray

class AiResponseFormatException(
    message: String,
    cause: Throwable? = null,
) : IllegalStateException(message, cause)

object AiResponseParser {
    fun parseStringArray(raw: String, expectedCount: Int): List<String> {
        try {
            var text = raw.trim()
            if (text.startsWith("```")) {
                text = text
                    .removePrefix("```json")
                    .removePrefix("```JSON")
                    .removePrefix("```")
                    .removeSuffix("```")
                    .trim()
            }
            val start = text.indexOf('[')
            val end = text.lastIndexOf(']')
            if (start >= 0 && end > start) {
                text = text.substring(start, end + 1)
            }
            val array = JSONArray(text)
            if (array.length() != expectedCount) {
                throw AiResponseFormatException(
                    "AI returned ${array.length()} results for $expectedCount paragraphs",
                )
            }
            return List(expectedCount) { index ->
                array.get(index).toString()
            }
        } catch (error: AiResponseFormatException) {
            throw error
        } catch (error: Exception) {
            throw AiResponseFormatException("AI did not return a JSON string array", error)
        }
    }
}
