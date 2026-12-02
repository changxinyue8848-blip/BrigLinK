package com.bubblelens.app.dlc

import android.content.Context
import android.content.SharedPreferences
import android.content.res.Resources
import com.bubblelens.api.BrigLinkApi
import com.bubblelens.api.dlc.DlcContext
import com.bubblelens.api.dlc.DlcModule
import com.bubblelens.api.dlc.HookHandler
import com.bubblelens.api.dlc.HookPoint

/**
 * [DlcContext] 的宿主实现。
 *
 * 模块只能通过这里注册处理器、读写自己的存储、写日志，
 * 拿不到宿主任何内部对象。
 */
class DlcContextImpl(
    private val appContext: Context,
    private val module: DlcModule,
    private val extensionResources: Resources?,
    private val hostVersionName: String,
    private val onRegister: (HookPoint, Int, HookHandler) -> Unit,
    private val onUnregister: (HookPoint) -> Unit,
) : DlcContext {

    override val context: Context get() = appContext

    override val hostVersion: String get() = hostVersionName

    override val hostApiVersion: Int get() = BrigLinkApi.API_VERSION

    /** 扩展自带的资源，DLC 需要解析自己的图标或字符串时用。 */
    fun extensionResources(): Resources? = extensionResources

    override fun register(point: HookPoint, priority: Int, handler: HookHandler) {
        onRegister(point, priority, handler)
    }

    override fun unregister(point: HookPoint) {
        onUnregister(point)
    }

    override fun preferences(): SharedPreferences =
        appContext.getSharedPreferences("dlc_${module.id}", Context.MODE_PRIVATE)

    override fun log(message: String) {
        android.util.Log.d("BrigLinkDlc[${module.id}]", message)
    }
}
