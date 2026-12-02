package com.bubblelens.app.extension

import com.bubblelens.api.engine.TranslationEngine
import com.bubblelens.app.translate.Translator

/**
 * 把对外契约 [TranslationEngine] 适配成宿主内部使用的 [Translator]。
 *
 * 宿主其余代码只认识 [Translator]，因此第三方引擎无需了解宿主内部类型。
 */
class EngineTranslatorAdapter(
    private val delegate: TranslationEngine,
) : Translator {

    override val engineLabel: String
        get() = delegate.engineLabel

    override suspend fun prepare() {
        delegate.prepare()
    }

    override suspend fun translate(text: String): String =
        delegate.translate(text)

    override suspend fun translateAll(texts: List<String>): List<String> =
        delegate.translateAll(texts)

    override fun close() {
        delegate.close()
    }
}
