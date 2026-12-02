package com.bubblelens.app.extension

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Resources
import android.util.Log
import com.bubblelens.api.BrigLinkApi
import com.bubblelens.api.BrigLinkEntryPoint
import com.bubblelens.api.BrigLinkExtension
import com.bubblelens.api.ExtensionInfo
import dalvik.system.PathClassLoader

/**
 * 一个已经加载完成的扩展。
 *
 * 保存包信息、类加载器和资源对象，供宿主解析扩展自带的图标与字体资源。
 */
class LoadedExtension(
    val info: ExtensionInfo,
    val extension: BrigLinkExtension,
    val classLoader: ClassLoader,
    val resources: Resources?,
)

/** 加载失败的记录，用于在设置页提示用户而不是静默失败。 */
data class ExtensionLoadFailure(
    val packageName: String,
    val reason: String,
)

/**
 * 扫描并动态加载第三方扩展 APK。
 *
 * 发现方式：扩展在自己的组件上声明 [BrigLinkApi.ACTION_EXTENSION] 的 intent-filter，
 * 并且在 `<application>` 里用 meta-data 声明入口类。宿主据此枚举、加载、实例化。
 *
 * 因为 targetSdk 35 受 Android 11 包可见性限制，宿主 manifest 必须声明
 * 对应 `<queries>`，否则查询结果恒为空。
 */
class ExtensionLoader(private val context: Context) {

    private val packageManager: PackageManager = context.packageManager

    /**
     * 扫描所有已安装扩展并实例化。
     *
     * 单个扩展失败不影响其他扩展，失败原因收集在返回值里。
     */
    fun scan(): Pair<List<LoadedExtension>, List<ExtensionLoadFailure>> {
        val loaded = mutableListOf<LoadedExtension>()
        val failures = mutableListOf<ExtensionLoadFailure>()

        val packages = queryExtensionPackages()
        for (packageName in packages) {
            if (packageName == context.packageName) continue
            try {
                val extensions = load(packageName)
                if (extensions.isNotEmpty()) {
                    loaded += extensions
                } else {
                    failures += ExtensionLoadFailure(packageName, "未声明入口类")
                }
            } catch (e: Throwable) {
                Log.w(TAG, "加载扩展失败: $packageName", e)
                failures += ExtensionLoadFailure(packageName, e.message ?: e::class.java.simpleName)
            }
        }
        return loaded to failures
    }

    /** 查询声明了扩展 action 的包名。 */
    private fun queryExtensionPackages(): Set<String> {
        val intent = Intent(BrigLinkApi.ACTION_EXTENSION)
        val result = mutableSetOf<String>()

        // 扩展可以以 Service、Activity 或 BroadcastReceiver 任一形式声明入口。
        runCatching {
            packageManager.queryIntentServices(intent, 0)
                .forEach { result += it.serviceInfo.packageName }
        }
        runCatching {
            packageManager.queryIntentActivities(intent, 0)
                .forEach { result += it.activityInfo.packageName }
        }
        runCatching {
            packageManager.queryBroadcastReceivers(intent, 0)
                .forEach { result += it.activityInfo.packageName }
        }
        return result
    }

    /** 加载单个包。返回 null 表示该包没有可用的入口声明。 */
    private fun load(packageName: String): List<LoadedExtension> {
        if (!ExtensionTrustPolicy.isTrusted(context, packageName)) {
            throw SecurityException(
                "扩展必须与宿主同签名，或证书指纹加入 trusted_extension_signatures",
            )
        }
        val appInfo = packageManager.getApplicationInfo(
            packageName,
            PackageManager.GET_META_DATA,
        )
        val metaData = appInfo.metaData ?: return emptyList()
        val entryClass = metaData.getString(BrigLinkApi.META_ENTRY_CLASS) ?: return emptyList()
        val declaredApi = when (val value = metaData.get(API_VERSION_META)) {
            is Number -> value.toInt()
            is String -> value.toIntOrNull()
            else -> null
        } ?: throw IllegalStateException("扩展缺少合法的 $API_VERSION_META")

        // 契约版本高于宿主时拒绝，避免调用不存在的方法。
        if (declaredApi < 1 || declaredApi > BrigLinkApi.API_VERSION) {
            throw IllegalStateException(
                "扩展契约版本 $declaredApi 不在宿主支持的 1..${BrigLinkApi.API_VERSION} 范围",
            )
        }

        // 父加载器用宿主的，扩展才能解析到 com.bubblelens.api 里的接口。
        val classLoader = PathClassLoader(appInfo.sourceDir, context.classLoader)
        val clazz = Class.forName(entryClass, true, classLoader)
        val instance = clazz.getDeclaredConstructor().newInstance()

        // 入口类可以是一个入口点（提供多个扩展），也可以直接是单个扩展。
        val extensions: List<BrigLinkExtension> = when (instance) {
            is BrigLinkEntryPoint -> instance.extensions()
            is BrigLinkExtension -> listOf(instance)
            else -> throw IllegalStateException(
                "$entryClass 既未实现 BrigLinkEntryPoint 也未实现 BrigLinkExtension",
            )
        }
        if (extensions.isEmpty()) return emptyList()

        val resources = runCatching {
            packageManager.getResourcesForApplication(appInfo)
        }.getOrNull()
        val versionName = runCatching {
            packageManager.getPackageInfo(packageName, 0).versionName
        }.getOrNull().orEmpty()

        return extensions.map { extension ->
            val info = ExtensionInfo(
                packageName = packageName,
                entryClass = entryClass,
                categoryHint = extension.category.ifBlank {
                    metaData.getString(CATEGORY_META) ?: ""
                },
                apiVersion = declaredApi,
                versionName = versionName,
            )
            LoadedExtension(info, extension, classLoader, resources)
        }
    }

    private companion object {
        const val TAG = "BrigLinkExtension"
        const val API_VERSION_META = "briglink.extension.apiVersion"
        const val CATEGORY_META = "briglink.extension.category"
    }
}
