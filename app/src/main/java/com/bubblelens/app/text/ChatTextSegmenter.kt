package com.bubblelens.app.text

import com.bubblelens.app.model.BubbleGroup
import com.bubblelens.app.model.OcrLine
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

object ChatTextSegmenter {
    private enum class Side { LEFT, RIGHT, CENTER }

    private data class MutableBubble(
        val lines: MutableList<OcrLine>,
        var side: Side,
        var leftReference: Float,
        var rightReference: Float,
        var averageHeight: Float,
    ) {
        val bottom: Int get() = lines.maxOf { it.bottom }
    }

    fun segment(lines: List<OcrLine>, screenWidth: Int): List<BubbleGroup> {
        if (screenWidth <= 0) return emptyList()

        val usable = mergeSideBySideFragments(
            lines
                .filter { it.text.isNotBlank() }
                .map { it.copy(text = normalizeWhitespace(it.text)) }
                .filter { it.text.isNotEmpty() },
        )
        if (usable.isEmpty()) return emptyList()

        val ordered = usable.sortedWith(compareBy<OcrLine> { it.top }.thenBy { it.left })
        val bubbles = mutableListOf<MutableBubble>()

        for (line in ordered) {
            val side = sideOf(line, screenWidth)
            val current = bubbles.lastOrNull()
            if (current != null && belongsToBubble(current, line, side, screenWidth)) {
                current.lines += line
                current.leftReference = median(current.lines.map { it.left.toFloat() })
                current.rightReference = median(current.lines.map { it.right.toFloat() })
                current.averageHeight = current.lines.map { it.height }.average().toFloat()
                if (side != Side.CENTER) current.side = side
            } else {
                bubbles += MutableBubble(
                    lines = mutableListOf(line),
                    side = side,
                    leftReference = line.left.toFloat(),
                    rightReference = line.right.toFloat(),
                    averageHeight = line.height.toFloat(),
                )
            }
        }

        return bubbles.mapIndexedNotNull { index, bubble ->
            val sourceText = joinWrappedLines(bubble.lines)
            val paragraphs = sourceText
                .split(Regex("\\n+"))
                .map { SentenceSplitter.split(it) }
                .filter { it.isNotEmpty() }
            if (paragraphs.isEmpty()) null
            else BubbleGroup(index = index + 1, sourceText = sourceText, paragraphs = paragraphs)
        }
    }

    private fun belongsToBubble(
        bubble: MutableBubble,
        line: OcrLine,
        side: Side,
        screenWidth: Int,
    ): Boolean {
        val gap = line.top - bubble.bottom
        val maxGap = max(bubble.averageHeight * 0.55f, 18f)
        if (gap < -bubble.averageHeight * 0.35f || gap > maxGap) return false

        val sameSide = side == bubble.side || side == Side.CENTER || bubble.side == Side.CENTER
        if (!sameSide) return false
        if (looksLikeMessageHeader(line, bubble.averageHeight)) return false

        val edgeTolerance = screenWidth * 0.12f
        val alignedToSide = when (side) {
            Side.LEFT -> abs(line.left - bubble.leftReference) <= edgeTolerance
            Side.RIGHT -> abs(line.right - bubble.rightReference) <= edgeTolerance
            Side.CENTER -> true
        }
        val horizontalOverlap = horizontalOverlapRatio(line, bubble.lines.last()) >= 0.28f
        return alignedToSide || horizontalOverlap
    }

    private fun mergeSideBySideFragments(lines: List<OcrLine>): List<OcrLine> {
        if (lines.isEmpty()) return emptyList()
        val remaining = lines.sortedWith(compareBy<OcrLine> { it.top }.thenBy { it.left }).toMutableList()
        val merged = mutableListOf<OcrLine>()

        while (remaining.isNotEmpty()) {
            val first = remaining.removeAt(0)
            val sameRow = remaining.filter { candidate ->
                val overlap = min(first.bottom, candidate.bottom) - max(first.top, candidate.top)
                overlap >= min(first.height, candidate.height) * 0.55f &&
                    horizontalGap(first, candidate) <= max(first.height, candidate.height) * 2.4f
            }
            if (sameRow.isEmpty()) {
                merged += first
                continue
            }
            remaining.removeAll(sameRow.toSet())
            val row = (sameRow + first).sortedBy { it.left }
            val separator = if (needsSpace(row.joinToString("") { it.text })) " " else ""
            merged += OcrLine(
                text = row.joinToString(separator) { it.text },
                left = row.minOf { it.left },
                top = row.minOf { it.top },
                right = row.maxOf { it.right },
                bottom = row.maxOf { it.bottom },
                confidence = row.map { it.confidence }.average().toFloat(),
            )
        }
        return merged
    }

    private fun horizontalGap(a: OcrLine, b: OcrLine): Int =
        when {
            a.right < b.left -> b.left - a.right
            b.right < a.left -> a.left - b.right
            else -> 0
        }

    private fun horizontalOverlapRatio(a: OcrLine, b: OcrLine): Float {
        val overlap = min(a.right, b.right) - max(a.left, b.left)
        if (overlap <= 0) return 0f
        return overlap.toFloat() / min(a.width, b.width)
    }

    private fun sideOf(line: OcrLine, screenWidth: Int): Side {
        val leftMargin = line.left
        val rightMargin = screenWidth - line.right
        val imbalance = abs(leftMargin - rightMargin)
        return when {
            imbalance < screenWidth * 0.08 -> Side.CENTER
            leftMargin < rightMargin -> Side.LEFT
            else -> Side.RIGHT
        }
    }

    private fun joinWrappedLines(lines: List<OcrLine>): String {
        if (lines.isEmpty()) return ""
        val builder = StringBuilder(lines.first().text)
        val averageHeight = lines.map { it.height }.average().toFloat()
        for (index in 1 until lines.size) {
            val gap = lines[index].top - lines[index - 1].bottom
            val previousText = lines[index - 1].text.trimEnd()
            val normalParagraphGap = gap > max(averageHeight * 0.42f, 14f) &&
                previousText.lastOrNull() in SENTENCE_ENDINGS
            val strongParagraphGap = gap > max(averageHeight * 0.85f, 28f)
            if (normalParagraphGap || strongParagraphGap) {
                builder.append('\n')
                builder.append(lines[index].text)
                continue
            }
            val previous = builder.lastOrNull()
            val next = lines[index].text.firstOrNull()
            when {
                previous == '-' && previous.isLetter() && next?.isLetter() == true -> {
                    builder.deleteCharAt(builder.lastIndex)
                }
                previous != null && next != null && isCjk(previous) && isCjk(next) -> Unit
                else -> builder.append(' ')
            }
            builder.append(lines[index].text)
        }
        return normalizeWhitespace(builder.toString())
    }

    private fun looksLikeMessageHeader(line: OcrLine, averageBodyHeight: Float): Boolean {
        val shorterThanBody = line.height < averageBodyHeight * 0.88f
        val hasMessageMetadata = Regex(
            "(^@)|(\\b\\d{1,2}:\\d{2}\\b)|(\\btoday\\b)|(\\byesterday\\b)|(今天|昨天|上午|下午)",
            RegexOption.IGNORE_CASE,
        ).containsMatchIn(line.text)
        return shorterThanBody && hasMessageMetadata && line.text.length <= 80
    }

    private fun needsSpace(text: String): Boolean {
        val last = text.lastOrNull() ?: return false
        return last.isLetterOrDigit() && !isCjk(last)
    }

    private fun isCjk(ch: Char): Boolean =
        ch in '\u3040'..'\u30ff' ||
            ch in '\u3400'..'\u4dbf' ||
            ch in '\u4e00'..'\u9fff' ||
            ch in '\uac00'..'\ud7af'

    private fun normalizeWhitespace(text: String): String =
        text.replace("\r\n", "\n")
            .replace('\r', '\n')
            .replace(Regex("[\\t ]+"), " ")
            .replace(Regex(" *\\n *"), "\n")
            .replace(Regex("\\n{3,}"), "\n\n")
            .trim()

    private fun median(values: List<Float>): Float {
        if (values.isEmpty()) return 0f
        val ordered = values.sorted()
        return ordered[ordered.size / 2]
    }

    private val SENTENCE_ENDINGS = setOf('.', '!', '?', '。', '！', '？', '…')
}
