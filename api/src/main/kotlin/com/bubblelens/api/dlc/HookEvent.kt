package com.bubblelens.api.dlc

import com.bubblelens.api.model.ApiOcrLine

/**
 * 流经挂载点的数据。
 *
 * 处理器返回修改后的副本；返回 null 表示放弃本次处理，宿主沿用原数据。
 */
data class HookEvent(

    /** 当前挂载点。 */
    val point: HookPoint,

    /** OCR 原始行，仅在 [HookPoint.OCR_RAW] 有效。 */
    val lines: List<ApiOcrLine> = emptyList(),

    /** 文本载荷：待译句子或已译句子，取决于挂载点。 */
    val texts: List<String> = emptyList(),

    /** 源语言代码。 */
    val sourceLanguage: String? = null,

    /** 目标语言代码。 */
    val targetLanguage: String? = null,

    /** 当前使用的引擎 id，便于 DLC 做条件判断。 */
    val engineId: String? = null,

    /** 扩展自定义的附加数据，原样透传。 */
    val extras: Map<String, String> = emptyMap(),
)

/**
 * 挂载点处理器。
 *
 * 必须是幂等且快速的：宿主在 UI 线程与后台线程都可能调用。
 * 耗时操作请自行切协程，不要阻塞返回。
 */
fun interface HookHandler {
    /**
     * @param event 进入挂载点的数据
     * @return 修改后的数据；返回 null 表示不修改
     */
    fun handle(event: HookEvent): HookEvent?
}
