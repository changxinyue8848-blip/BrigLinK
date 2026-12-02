package com.bubblelens.app.text

import org.junit.Assert.assertEquals
import org.junit.Test

class SentenceSplitterTest {
    @Test
    fun splitsLatinSentences() {
        assertEquals(
            listOf("Hello world.", "How are you?"),
            SentenceSplitter.split("Hello world. How are you?"),
        )
    }

    @Test
    fun keepsAbbreviationsAndDecimalsTogether() {
        assertEquals(
            listOf("Dr. Smith paid 3.14 dollars.", "Then he left."),
            SentenceSplitter.split("Dr. Smith paid 3.14 dollars. Then he left."),
        )
    }

    @Test
    fun splitsChineseParagraphsAndSentences() {
        assertEquals(
            listOf("版本 1.2 可用。", "第一句！", "这是第二段。"),
            SentenceSplitter.split("版本 1.2 可用。第一句！\n这是第二段。"),
        )
    }

    @Test
    fun keepsClosingQuotesWithSentence() {
        assertEquals(
            listOf("\"Are you ready?\"", "Yes."),
            SentenceSplitter.split("\"Are you ready?\" Yes."),
        )
    }
}
