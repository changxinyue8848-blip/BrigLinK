package com.bubblelens.app.translate

import android.content.Context
import com.bubblelens.app.extension.EngineRegistry
import com.bubblelens.app.settings.AppPreferences

/**
 * 翻译引擎的构造入口。
 *
 * 这里不再包含任何 `when(engine)` 分支：所有引擎（内置与第三方扩展）
 * 都登记在 [EngineRegistry] 里，按用户选中的 id 取用。
 * 新增引擎只需实现 [com.bubblelens.api.engine.TranslationEngineProvider]。
 */
object TranslatorFactory {

    fun create(
        context: Context,
        sourceCode: String,
        targetCode: String,
    ): Translator {
        EngineRegistry.ensureBuiltins(context)
        val preferences = AppPreferences(context)
        val engine = EngineRegistry.findById(preferences.engineId)
            ?: EngineRegistry.default()
        return engine.create(sourceCode, targetCode)
    }
}
