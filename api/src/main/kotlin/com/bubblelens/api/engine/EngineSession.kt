package com.bubblelens.api.engine

import android.content.Context

/**
 * 宿主提供的引擎运行时环境。
 *
 * 扩展通过它读取用户配置、访问网络、报告日志。扩展代码仍在宿主进程中运行，
 * 与宿主处于同一信任边界，不是安全沙箱。
 */
interface EngineSession {

    /** 宿主应用 Context。仅用于受信任扩展；不要用它读取宿主私有数据。 */
    val context: Context

    /**
     * 读取用户在设置界面填写并已被宿主保存的字段值。
     * 返回 null 表示用户没填。
     */
    fun config(key: String): String?

    /** 读取字符串配置，缺失时返回 [fallback]。 */
    fun config(key: String, fallback: String): String =
        config(key) ?: fallback

    /** 读取开关配置。[FieldType.BOOLEAN] 字段用这个。 */
    fun configBoolean(key: String, fallback: Boolean): Boolean =
        config(key)?.toBooleanStrictOrNull() ?: fallback

    /** 读取整数配置。[FieldType.NUMBER] 字段用这个。 */
    fun configInt(key: String, fallback: Int): Int =
        config(key)?.trim()?.toIntOrNull() ?: fallback

    /**
     * 读取敏感字段的明文。
     * 宿主已用 Keystore 解好密，扩展拿到明文只用于发起请求，不要落盘。
     */
    fun secret(key: String): String?

    /**
     * 是否应让本扩展的请求绕过系统 HTTP 代理、绑定物理网络。
     * 对应设置页的「API 与模型下载直连物理网络」。
     */
    val directPhysicalNetwork: Boolean

    /** 输出一条日志到宿主的调试面板。不要在这里输出密钥。 */
    fun log(message: String)
}
