package com.bubblelens.api.theme

import com.bubblelens.api.BrigLinkApi
import com.bubblelens.api.BrigLinkExtension

/**
 * 主题接口。
 *
 * 当前运行时主题覆盖悬浮球、译文卡片和运行时绘制的文本。主界面与设置页
 * 仍有编译期颜色资源，完整主题需要直接修改宿主资源。
 */
interface ThemeProvider : BrigLinkExtension {

    override val category: String get() = BrigLinkApi.CATEGORY_THEME

    /** 当前应应用的主题参数。宿主每次重建界面时读取一次。 */
    val tokens: ThemeTokens
}
