package com.bubblelens.app.ocr

import android.graphics.Bitmap
import androidx.annotation.StringRes
import com.bubblelens.app.R
import com.bubblelens.app.model.OcrLine
import com.bubblelens.app.model.OcrResult
import com.google.android.gms.tasks.Task
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.Text
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.TextRecognizer
import com.google.mlkit.vision.text.chinese.ChineseTextRecognizerOptions
import com.google.mlkit.vision.text.devanagari.DevanagariTextRecognizerOptions
import com.google.mlkit.vision.text.japanese.JapaneseTextRecognizerOptions
import com.google.mlkit.vision.text.korean.KoreanTextRecognizerOptions
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

enum class OcrScript(@StringRes val labelRes: Int) {
    AUTO(R.string.ocr_script_latin),
    LATIN(R.string.ocr_script_latin),
    CHINESE(R.string.ocr_script_chinese),
    JAPANESE(R.string.ocr_script_japanese),
    KOREAN(R.string.ocr_script_korean),
    DEVANAGARI(R.string.ocr_script_devanagari),
}

class OcrEngine {
    suspend fun recognize(bitmap: Bitmap, preferred: OcrScript): OcrResult {
        val candidates = if (preferred == OcrScript.AUTO) {
            listOf(
                OcrScript.CHINESE,
                OcrScript.LATIN,
                OcrScript.JAPANESE,
                OcrScript.KOREAN,
                OcrScript.DEVANAGARI,
            )
        } else {
            listOf(preferred)
        }

        var best: OcrResult? = null
        var bestScore = Double.NEGATIVE_INFINITY
        var lastError: Exception? = null

        for (script in candidates) {
            val recognizer = createRecognizer(script)
            try {
                val visionText = recognizer.process(InputImage.fromBitmap(bitmap, 0)).awaitTask()
                val lines = visionText.toOcrLines()
                val score = score(lines)
                if (score > bestScore) {
                    bestScore = score
                    best = OcrResult(lines = lines, script = script)
                }
                if (preferred == OcrScript.AUTO && score > 160 && hasStrongScriptEvidence(lines, script)) {
                    break
                }
            } catch (error: Exception) {
                lastError = error
            } finally {
                recognizer.close()
            }
        }

        if (best == null && lastError != null) throw lastError
        return best ?: OcrResult(emptyList(), preferred)
    }

    private fun createRecognizer(script: OcrScript): TextRecognizer = when (script) {
        OcrScript.LATIN, OcrScript.AUTO -> TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
        OcrScript.CHINESE -> TextRecognition.getClient(ChineseTextRecognizerOptions.Builder().build())
        OcrScript.JAPANESE -> TextRecognition.getClient(JapaneseTextRecognizerOptions.Builder().build())
        OcrScript.KOREAN -> TextRecognition.getClient(KoreanTextRecognizerOptions.Builder().build())
        OcrScript.DEVANAGARI -> TextRecognition.getClient(DevanagariTextRecognizerOptions.Builder().build())
    }

    private fun Text.toOcrLines(): List<OcrLine> =
        textBlocks.flatMap { block ->
            block.lines.mapNotNull { line ->
                val box = line.boundingBox ?: return@mapNotNull null
                OcrLine(
                    text = line.text,
                    left = box.left,
                    top = box.top,
                    right = box.right,
                    bottom = box.bottom,
                    confidence = line.confidence,
                )
            }
        }

    private fun score(lines: List<OcrLine>): Double {
        if (lines.isEmpty()) return 0.0
        val characters = lines.sumOf { line ->
            line.text.count { it.isLetterOrDigit() || isCjk(it) }
        }
        val confidence = lines.map { it.confidence.coerceIn(0f, 1f) }.average()
        return characters * (0.65 + confidence * 0.35) + lines.size * 2.0
    }

    private fun hasStrongScriptEvidence(lines: List<OcrLine>, script: OcrScript): Boolean {
        val text = lines.joinToString("") { it.text }
        return when (script) {
            OcrScript.CHINESE -> text.any { it in '\u4e00'..'\u9fff' }
            OcrScript.JAPANESE -> text.any { it in '\u3040'..'\u30ff' }
            OcrScript.KOREAN -> text.any { it in '\uac00'..'\ud7af' }
            OcrScript.DEVANAGARI -> text.any { it in '\u0900'..'\u097f' }
            OcrScript.LATIN, OcrScript.AUTO -> text.any { it.isLetter() && !isCjk(it) }
        }
    }

    private fun isCjk(ch: Char): Boolean =
        ch in '\u3040'..'\u30ff' ||
            ch in '\u4e00'..'\u9fff' ||
            ch in '\uac00'..'\ud7af'
}

internal suspend fun <T> Task<T>.awaitTask(): T = suspendCancellableCoroutine { continuation ->
    addOnSuccessListener { value ->
        if (continuation.isActive) continuation.resume(value)
    }
    addOnFailureListener { error ->
        if (continuation.isActive) continuation.resumeWithException(error)
    }
    addOnCanceledListener {
        continuation.cancel()
    }
}
