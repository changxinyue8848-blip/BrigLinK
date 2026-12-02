package com.bubblelens.api.dlc

import android.content.Intent
import com.bubblelens.api.BrigLinkApi
import com.bubblelens.api.BrigLinkExtension

/**
 * DLC 模块的功能声明。
 *
 * 宿主在启用前会把 [hooks] 展示给用户，让用户知道这个模块会介入哪一步。
 */
data class DlcManifest(
    /** 本模块要挂载的点。 */
    val hooks: Set<HookPoint>,

    /** 是否提供自己的设置界面。 */
    val hasSettingsUi: Boolean = false,

    /** 是否需要联网能力（仅用于提示，网络由 Android 权限本身控制）。 */
    val needsNetwork: Boolean = false,

    /** 一句话说明模块会做什么，展示在启用确认对话框中。 */
    val summary: String = "",
)

/**
 * DLC 附加功能接口。
 *
 * 实现它即得到一个可插拔的功能模块：宿主在会话开始前后调用 [onAttach]，
 * 模块通过 [DlcContext.register] 把逻辑挂到翻译管线上。
 *
 * 典型用途：自定义分段规则、术语表替换、译后处理、敏感词高亮、
 * 把结果转发到剪贴板或笔记应用、按应用名切换引擎。
 */
interface DlcModule : BrigLinkExtension {

    override val category: String get() = BrigLinkApi.CATEGORY_DLC

    /** 功能声明。 */
    val manifest: DlcManifest

    /** 宿主启用本模块时调用。在这里完成 register。 */
    fun onAttach(context: DlcContext)

    /** 宿主停用或退出时调用。应释放资源、注销处理器。 */
    fun onDetach()

    /**
     * 返回模块设置界面，返回 null 表示没有设置界面。
     * 宿主会在设置页显示入口并 startActivity。
     */
    fun settingsActivity(): Intent? = null
}
