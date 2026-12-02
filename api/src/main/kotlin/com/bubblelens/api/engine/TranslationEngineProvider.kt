package com.bubblelens.api.engine

import com.bubblelens.api.BrigLinkApi
import com.bubblelens.api.BrigLinkExtension

/**
 * AI 模型配置接口。新增一个翻译引擎只需实现它并在扩展清单中声明。
 *
 * 宿主会：
 * 1. 读出 [descriptor]，自动渲染配置界面（文本框、密钥框、下拉框、开关）
 * 2. 把用户填的 [EngineField] 值持久化，[FieldType.SECRET] 用 Keystore 加密
 * 3. 用户选中本引擎时调用 [create] 构造实例
 * 4. 通过 [EngineSession] 把配置回传给引擎
 *
 * 因此扩展不需要改宿主任何代码，也不需要自己处理密钥存储与界面。
 */
interface TranslationEngineProvider : BrigLinkExtension {

    override val category: String get() = BrigLinkApi.CATEGORY_ENGINE

    /** 引擎能力与配置界面描述。 */
    val descriptor: EngineDescriptor

    /**
     * 构造引擎实例。
     *
     * @param session 宿主提供的运行时环境，用于读取配置
     * @param sourceCode 源语言代码
     * @param targetCode 目标语言代码
     */
    fun create(
        session: EngineSession,
        sourceCode: String,
        targetCode: String,
    ): TranslationEngine
}
