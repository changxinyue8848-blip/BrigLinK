package com.bubblelens.app.text

import com.bubblelens.app.model.OcrLine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ChatTextSegmenterTest {
    @Test
    fun groupsWrappedLinesAndSplitsSentences() {
        val lines = listOf(
            OcrLine("Hello from a wrapped message.", 20, 100, 430, 140, 0.9f),
            OcrLine("It has a second sentence.", 20, 146, 430, 186, 0.9f),
            OcrLine("Reply on the right.", 700, 240, 1040, 280, 0.9f),
        )

        val groups = ChatTextSegmenter.segment(lines, screenWidth = 1080)

        assertEquals(2, groups.size)
        assertEquals(2, groups[0].sentences.size)
        assertEquals("Reply on the right.", groups[1].sentences.single())
    }

    @Test
    fun preservesParagraphWhenVerticalGapIsLargerThanWrappedLineGap() {
        val lines = listOf(
            OcrLine("First paragraph.", 40, 100, 580, 140, 0.9f),
            OcrLine("Second paragraph.", 40, 160, 590, 200, 0.9f),
        )

        val groups = ChatTextSegmenter.segment(lines, screenWidth = 1080)

        assertEquals(1, groups.size)
        assertEquals(2, groups.single().paragraphs.size)
        assertTrue(groups.single().sourceText.contains('\n'))
        assertEquals(2, groups.single().sentences.size)
    }

    @Test
    fun differentAlignmentStartsANewConversationBlock() {
        val lines = listOf(
            OcrLine("A left message.", 20, 100, 360, 140, 0.9f),
            OcrLine("A right reply.", 720, 150, 1050, 190, 0.9f),
        )

        val groups = ChatTextSegmenter.segment(lines, screenWidth = 1080)

        assertEquals(2, groups.size)
    }

    @Test
    fun keepsSlightlyWiderVisualLineInsideTheSameParagraph() {
        val lines = listOf(
            OcrLine("This sentence ends exactly at the wrap.", 20, 100, 1040, 140, 0.9f),
            OcrLine("It continues on the next visual line.", 20, 154, 1040, 194, 0.9f),
        )

        val group = ChatTextSegmenter.segment(lines, screenWidth = 1080).single()

        assertEquals(1, group.paragraphs.size)
        assertTrue(!group.sourceText.contains('\n'))
    }
}
