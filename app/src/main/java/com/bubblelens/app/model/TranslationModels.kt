package com.bubblelens.app.model

data class OcrLine(
    val text: String,
    val left: Int,
    val top: Int,
    val right: Int,
    val bottom: Int,
    val confidence: Float = 0f,
) {
    val width: Int get() = (right - left).coerceAtLeast(1)
    val height: Int get() = (bottom - top).coerceAtLeast(1)
    val centerX: Float get() = (left + right) / 2f
}

data class OcrResult(
    val lines: List<OcrLine>,
    val script: com.bubblelens.app.ocr.OcrScript,
)

data class BubbleGroup(
    val index: Int,
    val sourceText: String,
    val paragraphs: List<List<String>>,
) {
    val sentences: List<String> get() = paragraphs.flatten()
}

data class TranslatedSentence(
    val source: String,
    val translation: String,
    val startsParagraph: Boolean = false,
)

data class TranslatedBubble(
    val index: Int,
    val sourceText: String,
    val paragraphs: List<List<TranslatedSentence>>,
) {
    val sentences: List<TranslatedSentence> get() = paragraphs.flatten()
}

data class TranslationResult(
    val bubbles: List<TranslatedBubble>,
    val recognizerName: String,
    val sourceLanguageLabel: String,
    val targetLanguageLabel: String,
)
