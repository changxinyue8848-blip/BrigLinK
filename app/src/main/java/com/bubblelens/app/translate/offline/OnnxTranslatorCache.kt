package com.bubblelens.app.translate.offline

import java.io.File
import com.bubblelens.app.translate.TranslationEffort

object OnnxTranslatorCache {
    private var key: String? = null
    private var translator: OnnxOfflineTranslator? = null

    @Synchronized
    fun get(
        pack: OfflineModelPack,
        directory: File,
        sourceCode: String,
        targetCode: String,
        effort: TranslationEffort,
    ): OnnxOfflineTranslator {
        val requestedKey = "${pack.id}:$sourceCode:$targetCode:$effort:${directory.absolutePath}"
        val current = translator
        if (key == requestedKey && current != null) return current
        current?.release()
        return OnnxOfflineTranslator(pack, directory, sourceCode, targetCode, effort).also {
            key = requestedKey
            translator = it
        }
    }

    @Synchronized
    fun clear() {
        translator?.release()
        translator = null
        key = null
    }
}
