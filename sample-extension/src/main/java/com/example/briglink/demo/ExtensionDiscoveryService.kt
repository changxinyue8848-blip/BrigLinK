package com.example.briglink.demo

import android.app.Service
import android.content.Intent
import android.os.IBinder

/**
 * 空壳 Service，唯一作用是声明 `com.bubblelens.app.action.EXTENSION` 这个 action。
 *
 * 宿主受 Android 11 包可见性限制，必须靠 intent 查询才能发现扩展 APK，
 * 因此扩展必须有一个带该 intent-filter 的组件。Service 最轻量。
 */
class ExtensionDiscoveryService : Service() {
    override fun onBind(intent: Intent?): IBinder? = null
}
