package com.bubblelens.app.icon

import android.content.Context
import android.content.res.Resources
import android.graphics.Bitmap
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import androidx.core.content.ContextCompat
import androidx.core.content.res.ResourcesCompat
import com.bubblelens.api.icon.IconAsset
import com.bubblelens.api.icon.IconPackProvider
import com.bubblelens.api.icon.IconSlot
import com.bubblelens.app.R

/**
 * 图标解析器。
 *
 * 优先询问已启用的图标扩展，没提供则回退内置资源。
 * 这使扩展可以只换悬浮球而不影响通知栏图标。
 */
object IconManager {

    private var provider: IconPackProvider? = null
    private var providerResources: Resources? = null

    /** 当前图标包，null 表示使用内置图标。 */
    fun setProvider(next: IconPackProvider?, resources: Resources? = null) {
        provider = next
        providerResources = resources
    }

    fun currentProviderId(): String? = provider?.id

    /** 解析图标；返回 null 表示该槽位既没扩展提供也没有内置资源。 */
    fun resolve(context: Context, slot: IconSlot): Drawable? {
        provider?.icon(slot)?.let { asset ->
            assetToDrawable(context, asset)?.let { return it }
        }
        return builtin(context, slot)
    }

    /** 内置图标兜底。 */
    private fun builtin(context: Context, slot: IconSlot): Drawable? = when (slot) {
        IconSlot.BUBBLE ->
            ContextCompat.getDrawable(context, R.drawable.overlay_heart)

        IconSlot.NOTIFICATION ->
            ContextCompat.getDrawable(context, R.drawable.ic_notification)

        IconSlot.APP_LAUNCHER ->
            ContextCompat.getDrawable(context, R.mipmap.ic_launcher)

        // 按下态、卡片按钮默认没有独立资源，交给调用方处理
        IconSlot.BUBBLE_PRESSED,
        IconSlot.CARD_CLOSE,
        IconSlot.CARD_COLLAPSE,
        -> null
    }

    private fun assetToDrawable(context: Context, asset: IconAsset): Drawable? = when (asset) {
        is IconAsset.BitmapAsset ->
            BitmapDrawable(context.resources, asset.bitmap)

        is IconAsset.DrawableAsset -> asset.drawable

        // 资源 id 属于扩展 APK，必须用扩展的 Resources 解析。
        // 这里拿不到扩展 Resources 时返回 null 回退内置图标。
        is IconAsset.ResourceAsset -> runCatching {
            providerResources?.let {
                ResourcesCompat.getDrawable(it, asset.resId, context.theme)
            }
        }.getOrNull()
    }

    /** 便捷方法：给悬浮球取图，扩展没提供按下态时由调用方做反色。 */
    fun bubble(context: Context, pressed: Boolean): Drawable? {
        if (pressed) {
            provider?.icon(IconSlot.BUBBLE_PRESSED)?.let { asset ->
                assetToDrawable(context, asset)?.let { return it }
            }
        }
        return resolve(context, IconSlot.BUBBLE)
    }

    /** 供扩展内部使用：把位图缩放成图标。 */
    fun scaled(bitmap: Bitmap, sizePx: Int): Bitmap =
        if (bitmap.width == sizePx && bitmap.height == sizePx) {
            bitmap
        } else {
            Bitmap.createScaledBitmap(bitmap, sizePx, sizePx, true)
        }
}
