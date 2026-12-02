package com.bubblelens.app.translate

import com.bubblelens.app.text.SentenceSplitter

object TranslationBatcher {
    private const val MAX_CHARS_PER_PIECE = 1_800
    private const val MAX_CHARS_PER_BATCH = 4_200
    private const val MAX_PIECES_PER_BATCH = 8
    private const val FALLBACK_SPLIT_CHARS = 600

    private data class Piece(
        val originalIndex: Int,
        val text: String,
    )

    private data class Batch(
        val pieces: List<Piece>,
    )

    suspend fun translateAll(
        texts: List<String>,
        maxCharsPerPiece: Int = MAX_CHARS_PER_PIECE,
        maxCharsPerBatch: Int = MAX_CHARS_PER_BATCH,
        maxPiecesPerBatch: Int = MAX_PIECES_PER_BATCH,
        translateBatch: suspend (List<String>) -> List<String>,
    ): List<String> {
        if (texts.isEmpty()) return emptyList()

        val translatedByOriginal = MutableList(texts.size) { mutableListOf<String>() }
        val batches = buildBatches(
            texts = texts,
            maxCharsPerPiece = maxCharsPerPiece,
            maxCharsPerBatch = maxCharsPerBatch,
            maxPiecesPerBatch = maxPiecesPerBatch,
        )
        for (batch in batches) {
            val translated = translateRecovering(batch.pieces, translateBatch)
            if (translated.size != batch.pieces.size) {
                throw AiResponseFormatException(
                    "AI returned ${translated.size} results for ${batch.pieces.size} text chunks",
                )
            }
            batch.pieces.zip(translated).forEach { (piece, result) ->
                translatedByOriginal[piece.originalIndex] += result
            }
        }
        return texts.mapIndexed { index, original ->
            if (original.isBlank()) {
                original
            } else {
                translatedByOriginal[index].joinToString("\n")
            }
        }
    }

    private suspend fun translateRecovering(
        pieces: List<Piece>,
        translateBatch: suspend (List<String>) -> List<String>,
    ): List<String> {
        try {
            val translated = translateBatch(pieces.map { it.text })
            if (translated.size != pieces.size || translated.any { it.isBlank() }) {
                throw AiResponseFormatException(
                    "AI returned ${translated.size} usable results for ${pieces.size} text chunks",
                )
            }
            return translated
        } catch (error: AiResponseFormatException) {
            if (pieces.size > 1) {
                return pieces.flatMap { piece ->
                    translateRecovering(listOf(piece), translateBatch)
                }
            }
            val piece = pieces.single()
            if (piece.text.length <= FALLBACK_SPLIT_CHARS) throw error
            val smallerPieces = splitIntoSlices(piece, FALLBACK_SPLIT_CHARS)
            return translateRecovering(smallerPieces, translateBatch)
        }
    }

    private fun buildBatches(
        texts: List<String>,
        maxCharsPerPiece: Int,
        maxCharsPerBatch: Int,
        maxPiecesPerBatch: Int,
    ): List<Batch> {
        val batches = mutableListOf<MutableList<Piece>>()
        var current = mutableListOf<Piece>()
        var currentChars = 0

        texts.forEachIndexed { originalIndex, text ->
            if (text.isBlank()) return@forEachIndexed
            val pieces = splitIntoSlices(Piece(originalIndex, text), maxCharsPerPiece)
            for (piece in pieces) {
                val exceedsBatch = current.isNotEmpty() &&
                    (
                        current.size >= maxPiecesPerBatch ||
                            currentChars + piece.text.length > maxCharsPerBatch
                        )
                if (exceedsBatch) {
                    batches += current
                    current = mutableListOf()
                    currentChars = 0
                }
                current += piece
                currentChars += piece.text.length
            }
        }
        if (current.isNotEmpty()) batches += current
        return batches.map { Batch(it) }
    }

    private fun splitIntoSlices(piece: Piece, maxChars: Int): List<Piece> {
        if (piece.text.length <= maxChars) return listOf(piece)
        val packed = mutableListOf<String>()
        val current = StringBuilder()
        SentenceSplitter.split(piece.text, maxChars).forEach { sentence ->
            val separatorLength = if (current.isEmpty()) 0 else 1
            if (current.isNotEmpty() && current.length + separatorLength + sentence.length > maxChars) {
                packed += current.toString()
                current.clear()
            }
            if (current.isNotEmpty()) current.append('\n')
            current.append(sentence)
        }
        if (current.isNotEmpty()) packed += current.toString()
        return packed.map { text ->
            piece.copy(text = text)
        }
    }
}
