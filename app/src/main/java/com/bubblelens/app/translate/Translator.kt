package com.bubblelens.app.translate

import android.content.Context
import com.google.mlkit.common.model.DownloadConditions
import com.google.mlkit.nl.translate.Translation
import com.google.mlkit.nl.translate.TranslatorOptions
import com.bubblelens.app.ocr.awaitTask

interface Translator : AutoCloseable {
    val engineLabel: String
    suspend fun prepare()
    suspend fun translate(text: String): String
    suspend fun translateAll(texts: List<String>): List<String> =
        texts.map { translate(it) }
}

class MlKitTranslator(
    context: Context,
    private val sourceCode: String,
    private val targetCode: String,
) : Translator {
    override val engineLabel: String = context.getString(com.bubblelens.app.R.string.engine_mlkit)

    private val translator = Translation.getClient(
        TranslatorOptions.Builder()
            .setSourceLanguage(sourceCode)
            .setTargetLanguage(targetCode)
            .build(),
    )

    override suspend fun prepare() {
        if (sourceCode == targetCode) return
        val conditions = DownloadConditions.Builder().build()
        translator.downloadModelIfNeeded(conditions).awaitTask()
    }

    override suspend fun translate(text: String): String {
        if (sourceCode == targetCode || text.isBlank()) return text
        return translator.translate(text).awaitTask()
    }

    override fun close() {
        translator.close()
    }
}
