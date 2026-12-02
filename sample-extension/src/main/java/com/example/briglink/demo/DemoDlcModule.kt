package com.example.briglink.demo

import com.bubblelens.api.dlc.DlcContext
import com.bubblelens.api.dlc.DlcManifest
import com.bubblelens.api.dlc.DlcModule
import com.bubblelens.api.dlc.HookPoint

/**
 * 示例 DLC：给每段译文末尾加一个勾。
 *
 * 演示如何在译后挂载点修改数据。真实场景可以是术语表替换、
 * 敏感词高亮、把译文同步到剪贴板或笔记应用。
 */
class DemoDlcModule : DlcModule {

    override val id: String = "com.example.briglink.demo.dlc.mark"
    override val displayName: String = "示例：译后标记"
    override val version: String = "1.0.0"

    override val manifest: DlcManifest = DlcManifest(
        hooks = setOf(HookPoint.TRANSLATION_AFTER),
        summary = "在每段译文末尾追加一个 ✓，用于验证 DLC 挂载点是否生效。",
    )

    override fun onAttach(context: DlcContext) {
        context.log("attached, host=${context.hostVersion}")
        context.register(HookPoint.TRANSLATION_AFTER, priority = 0) { event ->
            event.copy(texts = event.texts.map { "$it ✓" })
        }
    }

    override fun onDetach() = Unit
}
