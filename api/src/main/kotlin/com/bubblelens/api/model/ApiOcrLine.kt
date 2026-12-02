package com.bubblelens.api.model

/**
 * OCR 识别出的一行文本及其屏幕坐标。
 *
 * 这是宿主 `com.bubblelens.app.model.OcrLine` 的对外镜像类型，
 * 让扩展模块不必依赖宿主实现类。
 */
data class ApiOcrLine(
    val text: String,
    val left: Int,
    val top: Int,
    val right: Int,
    val bottom: Int,
    val confidence: Float = 0f,
) {
    val width: Int get() = (right - left).coerceAtLeast(1)
    val height: Int get() = (bottom - top).coerceAtLeast(1)
    val centerX: Float get() = (left + right) / 2f
}
