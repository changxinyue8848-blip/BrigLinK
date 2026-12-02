package com.bubblelens.app.translate.offline

import ai.onnxruntime.OrtEnvironment
import com.bubblelens.app.translate.Translator
import com.bubblelens.app.translate.TranslationBatcher
import com.bubblelens.app.translate.TranslationEffort
import com.example.translate.onnx.OpusMTTranslator
import com.nwdxlgzs.translate.Polyglots
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale

class OnnxOfflineTranslator(
    private val pack: OfflineModelPack,
    private val modelDirectory: File,
    private val sourceCode: String,
    private val targetCode: String,
    private val effort: TranslationEffort,
) : Translator {
    override val engineLabel: String = pack.title

    private val loadMutex = Mutex()
    private val inferenceMutex = Mutex()
    private var opus: OpusMTTranslator? = null
    private var polyglots: Polyglots? = null
    private var loaded = false
    private var closed = false

    override suspend fun prepare() {
        if (loaded) return
        loadMutex.withLock {
            if (loaded) return
            if (closed) error("Offline translator is closed")
            if (pack.backend == OfflineBackend.OPUS_MT &&
                (pack.sourceCode != sourceCode || pack.targetCode != targetCode)
            ) {
                error(
                    "Model ${pack.id} supports ${pack.sourceCode}->${pack.targetCode}, " +
                        "not $sourceCode->$targetCode",
                )
            }
            withContext(Dispatchers.Default) {
                val environment = OrtEnvironment.getEnvironment()
                when (pack.backend) {
                    OfflineBackend.OPUS_MT -> {
                        opus = OpusMTTranslator(environment, modelDirectory.absolutePath)
                    }
                    OfflineBackend.M2M_100, OfflineBackend.NLLB_200 -> {
                        polyglots = Polyglots(environment, modelDirectory.absolutePath)
                    }
                    OfflineBackend.ML_KIT -> error("ML Kit is not an ONNX model")
                }
            }
            loaded = true
        }
    }

    override suspend fun translate(text: String): String {
        prepare()
        return inferenceMutex.withLock {
            withContext(Dispatchers.Default) {
                when (pack.backend) {
                    OfflineBackend.OPUS_MT -> opus?.translate(
                        text,
                        maxOutputTokens(),
                        beamCount(),
                        beamCount() * 2 + 1,
                    )
                    OfflineBackend.M2M_100 -> polyglots?.translate(
                        text,
                        sourceCode,
                        targetCode,
                        maxOutputTokens(),
                        beamCount(),
                        beamCount() * 2 + 1,
                    )
                    OfflineBackend.NLLB_200 -> polyglots?.translate(
                        text,
                        nllbCode(sourceCode),
                        nllbCode(targetCode),
                        maxOutputTokens(),
                        beamCount(),
                        beamCount() * 2 + 1,
                    )
                    OfflineBackend.ML_KIT -> null
                } ?: error("Offline model returned no result")
            }
        }
    }

    override suspend fun translateAll(texts: List<String>): List<String> =
        TranslationBatcher.translateAll(
            texts = texts,
            maxCharsPerPiece = OFFLINE_MAX_CHARS_PER_PIECE,
            maxCharsPerBatch = OFFLINE_MAX_CHARS_PER_BATCH,
            maxPiecesPerBatch = OFFLINE_MAX_PIECES_PER_BATCH,
        ) { batch ->
            batch.map { translate(it) }
        }

    override fun close() = Unit

    fun release() {
        if (closed) return
        closed = true
        opus?.close()
        polyglots?.close()
        opus = null
        polyglots = null
        loaded = false
    }

    private fun nllbCode(code: String): String = when (code.lowercase(Locale.ROOT)) {
        "en" -> "eng_Latn"
        "zh" -> "zho_Hans"
        "ja" -> "jpn_Jpan"
        "ko" -> "kor_Hang"
        "fr" -> "fra_Latn"
        "de" -> "deu_Latn"
        "es" -> "spa_Latn"
        "ru" -> "rus_Cyrl"
        "pt" -> "por_Latn"
        "it" -> "ita_Latn"
        "ar" -> "arb_Arab"
        "hi" -> "hin_Deva"
        "th" -> "tha_Thai"
        "vi" -> "vie_Latn"
        "id" -> "ind_Latn"
        "tr" -> "tur_Latn"
        "nl" -> "nld_Latn"
        "pl" -> "pol_Latn"
        "uk" -> "ukr_Cyrl"
        else -> error("NLLB does not support language code: $code")
    }

    private fun beamCount(): Int = when (effort) {
        TranslationEffort.LOW -> 1
        TranslationEffort.MEDIUM -> 2
        TranslationEffort.HIGH -> 4
    }

    private fun maxOutputTokens(): Int = when (effort) {
        TranslationEffort.LOW -> 128
        TranslationEffort.MEDIUM -> 160
        TranslationEffort.HIGH -> 192
    }

    private companion object {
        const val OFFLINE_MAX_CHARS_PER_PIECE = 600
        const val OFFLINE_MAX_CHARS_PER_BATCH = 1_800
        const val OFFLINE_MAX_PIECES_PER_BATCH = 8
    }
}
