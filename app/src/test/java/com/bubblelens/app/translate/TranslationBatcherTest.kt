package com.bubblelens.app.translate

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TranslationBatcherTest {
    @Test
    fun splitsLongParagraphsIntoOrderedRequests() = runBlocking {
        val first = "word ".repeat(1_500).trim()
        val second = "Short paragraph."
        var calls = 0

        val translated = TranslationBatcher.translateAll(listOf(first, second)) { batch ->
            calls++
            batch.map { text -> "translated:$text" }
        }

        assertTrue(calls >= 2)
        assertEquals(2, translated.size)
        assertTrue(translated[0].startsWith("translated:word"))
        assertEquals("translated:Short paragraph.", translated[1])
    }

    @Test
    fun retriesBatchesIndividuallyWhenAiMergesResults() = runBlocking {
        var calls = 0
        val translated = TranslationBatcher.translateAll(listOf("one", "two")) { batch ->
            calls++
            if (batch.size > 1) {
                throw AiResponseFormatException("merged")
            }
            batch.map { "ok:$it" }
        }

        assertEquals(listOf("ok:one", "ok:two"), translated)
        assertEquals(3, calls)
    }

    @Test
    fun leavesBlankParagraphOutOfTheRequest() = runBlocking {
        var requested = emptyList<String>()
        val translated = TranslationBatcher.translateAll(listOf("", "text")) { batch ->
            requested = batch
            batch.map { "translated:$it" }
        }

        assertEquals("", translated[0])
        assertEquals(listOf("text"), requested)
    }
}
