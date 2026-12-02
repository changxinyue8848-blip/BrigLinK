package com.bubblelens.api

/**
 * BrigLinK 扩展契约的全局常量。
 *
 * 宿主用 [API_VERSION] 与扩展声明的 [BrigLinkExtension.apiVersion] 做兼容判断：
 * 扩展的 apiVersion 大于宿主支持的版本时拒绝加载，避免调用到不存在的方法。
 *
 * 契约演进规则：
 * - 新增带默认实现的接口方法不升版本
 * - 修改/删除已有方法或数据类字段必须升版本
 */
object BrigLinkApi {

    /** 当前契约版本。 */
    const val API_VERSION: Int = 1

    /** 宿主包名。扩展可用它做存在性检查。 */
    const val HOST_PACKAGE: String = "com.bubblelens.app"

    /**
     * 扩展发现用的 action。
     * 扩展 APK 需在入口 Service 或 Activity 上声明该 action 的 intent-filter，
     * 宿主据此枚举已安装的扩展。运行前还会校验 APK 签名是否受信任。
     */
    const val ACTION_EXTENSION: String = "com.bubblelens.app.action.EXTENSION"

    /** 扩展在 <application> 中声明入口类名的 meta-data key。 */
    const val META_ENTRY_CLASS: String = "briglink.extension.entry"

    /** 扩展类别。宿主按类别把扩展渲染到不同设置分区。 */
    const val CATEGORY_ENGINE: String = "engine"
    const val CATEGORY_THEME: String = "theme"
    const val CATEGORY_ICON: String = "icon"
    const val CATEGORY_DLC: String = "dlc"
}
