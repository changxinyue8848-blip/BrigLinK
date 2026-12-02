package com.bubblelens.api.dlc

/**
 * 宿主在截图翻译流程中暴露的挂载点。
 *
 * 流程顺序：
 * ```
 * SESSION_START
 *   → OCR_RAW          （拿到 OCR 原始行）
 *   → TEXT_SEGMENTED   （消息块已合并、句子已切分）
 *   → TRANSLATION_BEFORE（即将送入引擎的文本）
 *   → TRANSLATION_AFTER （引擎返回的译文）
 *   → RESULT_PRESENTED  （卡片已展示）
 * SESSION_END
 * ```
 *
 * 当前实际分发 OCR_RAW、TRANSLATION_BEFORE、TRANSLATION_AFTER。
 * 其他枚举为契约预留，宿主尚未在主流程中调用。
 */
enum class HookPoint {
    /** 用户开启一次截图翻译会话。 */
    SESSION_START,

    /** OCR 完成，尚未分段。[HookEvent.lines] 有效。 */
    OCR_RAW,

    /** 文本已分块并切句。[HookEvent.texts] 为待翻译句子。 */
    TEXT_SEGMENTED,

    /** 翻译请求发出前，可改写待译文。 */
    TRANSLATION_BEFORE,

    /** 翻译返回后，可改写译文。 */
    TRANSLATION_AFTER,

    /** 结果卡片已渲染。只读通知。 */
    RESULT_PRESENTED,

    /** 用户点击悬浮球但尚未截图。可拦截。 */
    BUBBLE_TAPPED,

    /** 会话结束。 */
    SESSION_END,
}
