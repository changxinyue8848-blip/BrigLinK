package com.example.briglink.demo

import com.bubblelens.api.theme.ThemeProvider
import com.bubblelens.api.theme.ThemeTokens

/**
 * 示例主题：深色。
 *
 * 只需要给 [ThemeTokens] 赋值，不用写任何绘制代码。
 * 宿主会把悬浮球、译文卡片、窗口背景和状态栏一起换掉。
 */
class DemoThemeProvider : ThemeProvider {

    override val id: String = "com.example.briglink.demo.theme.night"
    override val displayName: String = "示例：夜间主题"
    override val version: String = "1.0.0"
    override val description: String = "深色配色，验证主题接口。"

    override val tokens: ThemeTokens = ThemeTokens(
        ink = 0xFFE6EDF3.toInt(),
        inkMuted = 0xFF8B949E.toInt(),
        paper = 0xFF0D1117.toInt(),
        surface = 0xFF161B22.toInt(),
        accent = 0xFF2F81F7.toInt(),
        outline = 0xFF30363D.toInt(),
        sourceBg = 0xFF161B22.toInt(),
        selectedPanel = 0xFF21262D.toInt(),
        bubble = 0xFF161B22.toInt(),
        bubblePressed = 0xFF2F81F7.toInt(),
        overlaySurface = 0xFF0D1117.toInt(),
        overlayInk = 0xFFE6EDF3.toInt(),
        overlayMuted = 0xFF8B949E.toInt(),
        overlayOutline = 0xFF30363D.toInt(),
        overlaySource = 0xFF161B22.toInt(),
        overlayTranslation = 0xFF0D1117.toInt(),
        translationTextSizeSp = 16f,
        cornerRadiusDp = 18f,
        isDark = true,
    )
}
