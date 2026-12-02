package com.bubblelens.app.text

import java.util.Locale

object SentenceSplitter {
    private val abbreviations = setOf(
        "mr", "mrs", "ms", "dr", "prof", "sr", "jr", "st",
        "e.g", "i.e", "etc", "vs", "no", "approx", "fig", "dept",
    )
    private val closingMarks = setOf('"', '\'', '”', '’', '」', '』', ')', ']', '）', '】')

    fun split(text: String, maxChars: Int = 600): List<String> {
        val normalized = text
            .replace("\r\n", "\n")
            .replace('\r', '\n')
            .trim()
        if (normalized.isEmpty()) return emptyList()

        val result = mutableListOf<String>()
        val current = StringBuilder()
        var i = 0

        fun flush() {
            val sentence = current.toString().trim()
            if (sentence.isNotEmpty()) {
                result += splitOversized(sentence, maxChars)
            }
            current.clear()
        }

        while (i < normalized.length) {
            val ch = normalized[i]
            if (ch == '\n') {
                flush()
                i++
                continue
            }

            if (ch == '…' || ch == '.') {
                val runStart = i
                while (i < normalized.length && normalized[i] == ch) i++
                val run = normalized.substring(runStart, i)
                current.append(run)

                val isEllipsis = run.length > 1
                val isDecimal = ch == '.' &&
                    runStart > 0 &&
                    i < normalized.length &&
                    normalized[runStart - 1].isDigit() &&
                    normalized[i].isDigit()
                val isAbbreviation = ch == '.' && isKnownAbbreviation(current)

                if (!isDecimal && !isAbbreviation && (isEllipsis || ch == '.')) {
                    i = appendClosingMarks(normalized, i, current)
                    flush()
                }
                continue
            }

            if (ch in charArrayOf('!', '?', '。', '！', '？')) {
                current.append(ch)
                i++
                while (i < normalized.length && normalized[i] in charArrayOf('!', '?', '。', '！', '？')) {
                    current.append(normalized[i])
                    i++
                }
                i = appendClosingMarks(normalized, i, current)
                flush()
                continue
            }

            current.append(ch)
            i++
        }

        flush()
        return result
    }

    private fun appendClosingMarks(text: String, start: Int, target: StringBuilder): Int {
        var index = start
        while (index < text.length && text[index] in closingMarks) {
            target.append(text[index])
            index++
        }
        return index
    }

    private fun isKnownAbbreviation(current: StringBuilder): Boolean {
        val token = current
            .dropLastWhile { !it.isLetter() && it != '.' }
            .trim()
            .trimEnd('.')
            .toString()
            .substringAfterLast(' ')
            .lowercase(Locale.ROOT)
        return token in abbreviations || token.matches(Regex("[a-z]"))
    }

    private fun splitOversized(sentence: String, maxChars: Int): List<String> {
        if (sentence.length <= maxChars) return listOf(sentence)

        val chunks = mutableListOf<String>()
        var remaining = sentence
        while (remaining.length > maxChars) {
            val window = remaining.take(maxChars)
            val cutAt = window.lastIndexOfAny(charArrayOf(' ', '，', ',', '、', '：', ':'))
                .takeIf { it > maxChars / 2 }
                ?: maxChars
            chunks += remaining.substring(0, cutAt).trim()
            remaining = remaining.substring(cutAt).trim()
        }
        if (remaining.isNotEmpty()) chunks += remaining
        return chunks
    }
}
