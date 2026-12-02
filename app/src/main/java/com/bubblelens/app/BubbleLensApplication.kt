package com.bubblelens.app

import android.app.Application
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.os.LocaleListCompat
import com.bubblelens.api.dlc.DlcModule
import com.bubblelens.api.icon.IconPackProvider
import com.bubblelens.api.theme.ThemeProvider
import com.bubblelens.app.dlc.DlcHost
import com.bubblelens.app.extension.EngineRegistry
import com.bubblelens.app.extension.ExtensionLoader
import com.bubblelens.app.icon.IconManager
import com.bubblelens.app.network.NetworkRoute
import com.bubblelens.app.settings.AppPreferences
import com.bubblelens.app.theme.ThemeManager

class BubbleLensApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        applySavedLocale(this)
        NetworkRoute(this).applyPolicy()
        bootstrapExtensions()
    }

    /**
     * 扫描并挂载所有已安装扩展。
     *
     * 在进程启动时做一次，之后注册表、主题、图标、DLC 都从全局单例取用。
     * 任一扩展异常都不会影响应用启动。
     */
    private fun bootstrapExtensions() {
        EngineRegistry.ensureBuiltins(this)

        val (loaded, failures) = ExtensionLoader(this).scan()
        loaded.forEach { EngineRegistry.registerExternal(it) }

        val preferences = AppPreferences(this)
        val selectedTheme = loaded.firstOrNull {
            it.extension is ThemeProvider &&
                it.extension.id == preferences.selectedThemeProviderId
        }
        ThemeManager.setProvider(selectedTheme?.extension as? ThemeProvider)

        val selectedIcons = loaded.firstOrNull {
            it.extension is IconPackProvider &&
                it.extension.id == preferences.selectedIconProviderId
        }
        IconManager.setProvider(
            selectedIcons?.extension as? IconPackProvider,
            selectedIcons?.resources,
        )

        val hostVersion = runCatching {
            packageManager.getPackageInfo(packageName, 0).versionName
        }.getOrNull().orEmpty()

        DlcHost.attachAll(this, loaded, hostVersion)

        if (failures.isNotEmpty()) {
            android.util.Log.w(
                "BrigLinkExtension",
                "扩展加载失败 ${failures.size} 个: ${failures.joinToString { "${it.packageName}(${it.reason})" }}",
            )
        }
        android.util.Log.d(
            "BrigLinkExtension",
            "扩展已挂载: 引擎=${EngineRegistry.all().size} DLC=${DlcHost.attachedIds().size} " +
                "主题=${ThemeManager.currentProviderId() ?: "内置"} " +
                "图标=${IconManager.currentProviderId() ?: "内置"}",
        )

        // 记录实现了 DLC 但没有成功挂载的模块，供设置页展示。
        loaded.filter { it.extension is DlcModule && !DlcHost.attachedIds().contains(it.extension.id) }
            .forEach { android.util.Log.w("BrigLinkDlc", "未能挂载 ${it.extension.id}") }
    }

    companion object {
        fun applySavedLocale(application: Application) {
            val tag = AppPreferences(application).appLanguageTag
            val locales = if (tag.isBlank()) {
                LocaleListCompat.getEmptyLocaleList()
            } else {
                LocaleListCompat.forLanguageTags(tag)
            }
            AppCompatDelegate.setApplicationLocales(locales)
        }
    }
}
