package com.bubblelens.api.theme

/**
 * 一套主题的完整表现参数。
 *
 * 颜色全部是 ARGB Int（`0xAARRGGBB`），扩展可以直接写十六进制字面量。
 * 所有字段都有默认值，扩展只需覆写想改的部分，其余继承默认浅色主题。
 *
 * 与宿主现有 resources 的对应关系：
 * - [ink] → `@color/ink`
 * - [overlaySurface] → `@color/overlay_surface`
 * - [bubbleSizeDp] → 悬浮球 50dp
 * - [translationTextSizeSp] → 译文 16sp
 */
data class ThemeTokens(

    // ---------- 主界面 ----------

    /** 主文字色。 */
    val ink: Int = 0xFF111111.toInt(),

    /** 次级文字色。 */
    val inkMuted: Int = 0xFF5F5F5F.toInt(),

    /** 页面背景。 */
    val paper: Int = 0xFFFFFFFF.toInt(),

    /** 卡片/输入框表面。 */
    val surface: Int = 0xFFFFFFFF.toInt(),

    /** 强调色，按钮与选中态。 */
    val accent: Int = 0xFF111111.toInt(),

    /** 描边色。 */
    val outline: Int = 0xFFD2D2D2.toInt(),

    /** 原文区背景。 */
    val sourceBg: Int = 0xFFF5F5F5.toInt(),

    /** 选中面板背景。 */
    val selectedPanel: Int = 0xFFE9E9E9.toInt(),

    /** 悬浮球常态背景。 */
    val bubble: Int = 0xFFFFFFFF.toInt(),

    /** 悬浮球按下背景。 */
    val bubblePressed: Int = 0xFF111111.toInt(),

    // ---------- 悬浮译文卡片 ----------

    /** 卡片背景。 */
    val overlaySurface: Int = 0xFF0A0A0A.toInt(),

    /** 卡片正文色。 */
    val overlayInk: Int = 0xFFF7F7F7.toInt(),

    /** 卡片次级文字色。 */
    val overlayMuted: Int = 0xFFB8B8B8.toInt(),

    /** 卡片描边色。 */
    val overlayOutline: Int = 0xFF3A3A3A.toInt(),

    /** 卡片内原文块背景。 */
    val overlaySource: Int = 0xFF181818.toInt(),

    /** 卡片内译文块背景。 */
    val overlayTranslation: Int = 0xFF101010.toInt(),

    // ---------- 版式 ----------

    /** 悬浮球边长，单位 dp。 */
    val bubbleSizeDp: Int = 50,

    /** 译文正文字号，单位 sp。 */
    val translationTextSizeSp: Float = 16f,

    /** 原文展示字号，单位 sp。 */
    val sourceTextSizeSp: Float = 13f,

    /** 卡片与按钮圆角，单位 dp。 */
    val cornerRadiusDp: Float = 16f,

    /**
     * 字体族名。null 表示跟随系统。
     * 可以是系统字体名（"serif"、"sans-serif-condensed"），
     * 也可以是扩展 APK 内置的字体资源路径。
     */
    val fontFamily: String? = null,

    /** 是否为深色主题，宿主据此调整状态栏图标明暗。 */
    val isDark: Boolean = false,
)
