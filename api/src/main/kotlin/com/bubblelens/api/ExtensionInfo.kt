package com.bubblelens.api

/**
 * 扩展 APK 的发现描述。
 *
 * 宿主扫描已安装应用时会读取扩展 `<application>` 下的 meta-data，
 * 构造本对象用于展示与版本校验，无需解包 APK。
 */
data class ExtensionInfo(
    /** 扩展 APK 的包名。 */
    val packageName: String,

    /** 入口类全限定名。 */
    val entryClass: String,

    /** 扩展自报的类别，取自 meta-data，仅用于列表预分类。 */
    val categoryHint: String = "",

    /** 扩展 APK 内声明的契约版本。 */
    val apiVersion: Int = 0,

    /** 扩展 APK 自身版本名。 */
    val versionName: String = "",
)
