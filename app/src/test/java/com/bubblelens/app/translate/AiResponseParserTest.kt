package com.bubblelens.app.translate

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class AiResponseParserTest {
    @Test
    fun parsesPlainJsonArray() {
        assertEquals(
            listOf("第一段", "Second paragraph."),
            AiResponseParser.parseStringArray(
                """["第一段","Second paragraph."]""",
                2,
            ),
        )
    }

    @Test
    fun acceptsMarkdownCodeFence() {
        assertEquals(
            listOf("one", "two"),
            AiResponseParser.parseStringArray(
                "```json\n[\"one\", \"two\"]\n```",
                2,
            ),
        )
    }

    @Test
    fun rejectsMismatchedParagraphCount() {
        assertThrows(IllegalStateException::class.java) {
            AiResponseParser.parseStringArray("[\"only one\"]", 2)
        }
    }
}
