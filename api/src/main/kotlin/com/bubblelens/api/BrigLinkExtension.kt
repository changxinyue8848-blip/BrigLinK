package com.bubblelens.api

/**
 * 所有扩展的共同基类。
 *
 * 一个扩展 APK 可以同时实现多类扩展（例如同时提供一套主题和一个翻译引擎），
 * 但必须整体通过 [id] 唯一标识。
 */
interface BrigLinkExtension {

    /**
     * 全局唯一标识，建议反向域名，如 `com.example.engine.azure`。
     * 宿主用它做去重、持久化选中状态、以及配置命名空间隔离。
     */
    val id: String

    /** 展示名，直接显示在设置界面。 */
    val displayName: String

    /** 扩展自身版本，仅用于展示与排障。 */
    val version: String

    /**
     * 扩展编译时对照的契约版本，必须 <= 宿主的 [BrigLinkApi.API_VERSION]。
     */
    val apiVersion: Int get() = BrigLinkApi.API_VERSION

    /** 一句话说明，可为空。 */
    val description: String get() = ""

    /** 扩展类别，取 [BrigLinkApi] 中的 CATEGORY_* 常量。 */
    val category: String
}
