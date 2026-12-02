package com.bubblelens.api.icon

import com.bubblelens.api.BrigLinkApi
import com.bubblelens.api.BrigLinkExtension

/**
 * 图标接口。
 *
 * 宿主在需要图标时按 [IconSlot] 询问，扩展返回 null 即回退内置图标，
 * 因此可以只替换悬浮球而保持其他图标不变。
 *
 * 实现方注意：同一个槽位可能被多次询问，建议缓存 [IconAsset]，避免重复解码。
 * 当前运行时已接入 BUBBLE 与 BUBBLE_PRESSED；其他槽位为后续扩展预留。
 */
interface IconPackProvider : BrigLinkExtension {

    override val category: String get() = BrigLinkApi.CATEGORY_ICON

    /**
     * 返回指定槽位的图标，没有则返回 null。
     * 宿主在每次绘制悬浮窗或重建界面时调用。
     */
    fun icon(slot: IconSlot): IconAsset?
}
