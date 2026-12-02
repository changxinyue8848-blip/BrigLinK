package com.example.briglink.demo

import com.bubblelens.api.engine.EngineCategory
import com.bubblelens.api.engine.EngineDescriptor
import com.bubblelens.api.engine.EngineField
import com.bubblelens.api.engine.EngineSession
import com.bubblelens.api.engine.FieldType
import com.bubblelens.api.engine.TranslationEngine
import com.bubblelens.api.engine.TranslationEngineProvider

/**
 * 示例翻译引擎。
 *
 * 不联网、不调用任何真实服务，只把原文加个前缀返回，
 * 用来验证「宿主发现扩展 → 设置页自动出现配置项 → 选中后走通翻译管线」这条链路。
 */
class DemoEngineProvider : TranslationEngineProvider {

    override val id: String = "com.example.briglink.demo.engine.echo"
    override val displayName: String = "示例：回显引擎"
    override val version: String = "1.0.0"
    override val description: String = "把原文原样返回并加前缀，用于验证扩展管线。"

    override val descriptor: EngineDescriptor = EngineDescriptor(
        label = "示例：回显引擎",
        category = EngineCategory.CUSTOM,
        fields = listOf(
            EngineField(
                key = "prefix",
                label = "输出前缀",
                type = FieldType.TEXT,
                defaultValue = "[demo] ",
                hint = "会加在每段译文前面",
            ),
            EngineField(
                key = "token",
                label = "示例密钥",
                type = FieldType.SECRET,
                hint = "演示宿主用 Keystore 加密保存第三方密钥",
            ),
            EngineField(
                key = "uppercase",
                label = "转成大写",
                type = FieldType.BOOLEAN,
                defaultValue = "false",
            ),
        ),
        sendsTextToNetwork = false,
    )

    override fun create(
        session: EngineSession,
        sourceCode: String,
        targetCode: String,
    ): TranslationEngine = DemoEngine(session)
}

/** 真正的翻译实现。配置全部从宿主传进来的 session 读取。 */
private class DemoEngine(private val session: EngineSession) : TranslationEngine {

    override val engineLabel: String = "示例回显"

    private val prefix: String = session.config("prefix", "[demo] ")
    private val uppercase: Boolean = session.configBoolean("uppercase", false)

    override suspend fun prepare() {
        // 真实引擎在这里加载模型或刷新 token。
        session.log("prepare: $prefix, uppercase=$uppercase")
    }

    override suspend fun translate(text: String): String {
        val body = if (uppercase) text.uppercase() else text
        return prefix + body
    }

    override fun close() = Unit
}
