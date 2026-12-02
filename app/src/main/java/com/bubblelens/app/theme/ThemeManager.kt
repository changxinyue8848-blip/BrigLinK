package com.bubblelens.app.theme

import android.graphics.drawable.ColorDrawable
import android.view.View
import android.view.Window
import androidx.core.view.WindowCompat
import com.bubblelens.api.theme.ThemeProvider
import com.bubblelens.api.theme.ThemeTokens

/**
 * 主题的唯一权威数据源。
 *
 * 内置默认主题是 [ThemeTokens] 的默认值（等价于原本 colors.xml 的浅色方案）。
 * 装了主题扩展后，所有从这里取色的界面立即跟着变。
 *
 * 说明：XML 布局里以 `@color/xxx` 写死的颜色不受运行时主题影响，
 * 因为那些是编译期资源。已经改用 [tokens] 取色的部分（悬浮球、译文卡片、
 * 窗口背景、状态栏）会实时切换。扩展若要影响 XML 颜色，
 * 可通过提供自定义布局或后续的 overlay 资源机制实现。
 */
object ThemeManager {

    private var provider: ThemeProvider? = null

    /** 当前生效的主题。 */
    @Volatile
    var tokens: ThemeTokens = ThemeTokens()
        private set

    /** 切换主题提供者；传 null 恢复内置默认主题。 */
    fun setProvider(next: ThemeProvider?) {
        provider = next
        tokens = next?.tokens ?: ThemeTokens()
    }

    /** 当前主题提供者的 id，没有则为内置。 */
    fun currentProviderId(): String? = provider?.id

    /**
     * 把主题应用到窗口：背景、状态栏、导航栏、状态栏图标明暗。
     * 在 Activity 的 onCreate 里 setContentView 之后调用。
     */
    fun applyToWindow(window: Window) {
        val theme = tokens
        window.setBackgroundDrawable(ColorDrawable(theme.paper))
        @Suppress("DEPRECATION")
        run {
            window.statusBarColor = theme.paper
            window.navigationBarColor = theme.paper
        }
        WindowCompat.getInsetsController(window, window.decorView)
            .isAppearanceLightStatusBars = !theme.isDark
    }

    /** 给视图设置主题文字色，便于弹窗等不经过 XML 的场景。 */
    fun tintText(view: View) {
        (view as? android.widget.TextView)?.setTextColor(tokens.ink)
    }
}
