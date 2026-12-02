package com.bubblelens.api.dlc

import android.content.Context
import android.content.SharedPreferences

/**
 * 宿主提供给 DLC 模块的能力上下文。
 *
 * DLC 代码仍在宿主进程中运行，与宿主处于同一信任边界，不是安全沙箱。
 * 内置存储 API 已做命名空间隔离，但恶意的同进程代码仍能访问宿主 UID 的资源。
 */
interface DlcContext {

    /** 宿主应用 Context。仅用于受信任模块。 */
    val context: Context

    /** 宿主版本名，用于做兼容分支。 */
    val hostVersion: String

    /** 宿主支持的契约版本。 */
    val hostApiVersion: Int

    /**
     * 注册一个挂载点处理器。
     *
     * @param point 挂载点
     * @param priority 数值越大越先执行；同优先级按注册顺序
     * @param handler 处理器
     */
    fun register(point: HookPoint, priority: Int = 0, handler: HookHandler)

    /** 注销某个挂载点上的全部处理器。DLC 卸载时宿主会调用。 */
    fun unregister(point: HookPoint)

    /**
     * DLC 专属的持久化存储，与宿主设置完全隔离，
     * 键名已按扩展 id 加前缀，不会互相覆盖。
     */
    fun preferences(): SharedPreferences

    /** 写日志到宿主调试面板。 */
    fun log(message: String)
}
