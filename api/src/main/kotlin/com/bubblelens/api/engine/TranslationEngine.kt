package com.bubblelens.api.engine

/**
 * 一个已构造好的翻译引擎实例。
 *
 * 生命周期：宿主为每个语言对创建实例 → 调用一次 [prepare] → 多次 [translate] → [close]。
 * [prepare] 中可做模型加载、握手、token 刷新等准备工作。
 *
 * 实现要求：
 * - [translate] 可能被并发调用，实现需自行加锁
 * - 输入已是按段落切好的文本，不要再次切句
 * - 失败时抛异常，宿主会展示错误并保持界面可用
 */
interface TranslationEngine : AutoCloseable {

    /** 显示在译文卡片标题上的引擎名。 */
    val engineLabel: String

    /** 准备资源。同一实例只会被调用一次。 */
    suspend fun prepare()

    /** 翻译单段文本。[text] 不会为空串。 */
    suspend fun translate(text: String): String

    /**
     * 批量翻译。宿主在长文本场景会优先调用它以减少网络往返。
     * 默认逐个调用 [translate]；能合并请求的引擎应覆写。
     */
    suspend fun translateAll(texts: List<String>): List<String> =
        texts.map { translate(it) }

    override fun close() {}
}
