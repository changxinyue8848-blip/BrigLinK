package com.bubblelens.api.icon

import android.graphics.Bitmap
import android.graphics.drawable.Drawable

/**
 * 可替换的图标槽位。
 *
 * 宿主在渲染每个位置时向 [IconPackProvider] 询问对应槽位；
 * 返回 null 则回退到内置图标。
 */
enum class IconSlot {
    /** 悬浮球常态。默认是内置的心形线稿。 */
    BUBBLE,

    /** 悬浮球按下态。未提供时宿主对 [BUBBLE] 做反色处理。 */
    BUBBLE_PRESSED,

    /** 前台服务的状态栏通知小图标。要求单色，宿主会做着色。 */
    NOTIFICATION,

    /** 桌面启动器图标。 */
    APP_LAUNCHER,

    /** 译文卡片上的关闭按钮。 */
    CARD_CLOSE,

    /** 译文卡片上的折叠按钮。 */
    CARD_COLLAPSE,
}

/**
 * 一个图标资源。
 *
 * 三种形态按需选择：
 * - [Bitmap] 最直接，适合 PNG/截图类图标
 * - [Drawable] 最灵活，适合自适应或动画图标
 * - [Resource] 仅当图标位于扩展 APK 内部资源时使用
 */
sealed interface IconAsset {

    /** 位图图标。宿主会按槽位尺寸缩放。 */
    data class BitmapAsset(val bitmap: Bitmap) : IconAsset

    /** Drawable 图标。宿主直接贴到 ImageView 上。 */
    data class DrawableAsset(val drawable: Drawable) : IconAsset

    /**
     * 扩展 APK 内的资源 id。
     * 宿主会用扩展的 Resources 解析它，因此必须来自扩展自身的 R 类。
     */
    data class ResourceAsset(val resId: Int) : IconAsset
}
