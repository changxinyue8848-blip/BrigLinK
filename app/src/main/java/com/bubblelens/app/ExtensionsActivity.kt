package com.bubblelens.app

import android.os.Bundle
import android.view.View
import android.widget.AdapterView
import android.widget.ArrayAdapter
import android.widget.LinearLayout
import android.widget.Spinner
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import com.bubblelens.app.dlc.DlcHost
import com.bubblelens.app.extension.EngineRegistry
import com.bubblelens.app.extension.ExtensionLoader
import com.bubblelens.app.extension.LoadedExtension
import com.bubblelens.app.icon.IconManager
import com.bubblelens.app.settings.AppPreferences
import com.bubblelens.app.theme.ThemeManager
import com.google.android.material.materialswitch.MaterialSwitch
import com.bubblelens.api.dlc.DlcModule
import com.bubblelens.api.engine.TranslationEngineProvider
import com.bubblelens.api.icon.IconPackProvider
import com.bubblelens.api.theme.ThemeProvider

class ExtensionsActivity : AppCompatActivity() {
    private lateinit var preferences: AppPreferences
    private lateinit var allowUntrusted: MaterialSwitch
    private lateinit var themeSpinner: Spinner
    private lateinit var iconSpinner: Spinner
    private lateinit var packageList: LinearLayout
    private lateinit var loadStatus: TextView
    private var themeExtensions: List<LoadedExtension> = emptyList()
    private var iconExtensions: List<LoadedExtension> = emptyList()
    private var bindingSelection = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_extensions)
        preferences = AppPreferences(this)
        allowUntrusted = findViewById(R.id.allowUntrustedExtensionsSwitch)
        themeSpinner = findViewById(R.id.themeProviderSpinner)
        iconSpinner = findViewById(R.id.iconProviderSpinner)
        packageList = findViewById(R.id.extensionPackageList)
        loadStatus = findViewById(R.id.extensionLoadStatus)

        allowUntrusted.isChecked = preferences.allowUntrustedExtensions
        allowUntrusted.setOnCheckedChangeListener { _, checked ->
            if (preferences.allowUntrustedExtensions != checked) {
                preferences.allowUntrustedExtensions = checked
                refreshExtensions()
            }
        }
        refreshExtensions()
    }

    private fun refreshExtensions() {
        EngineRegistry.ensureBuiltins(this)
        val (loaded, failures) = ExtensionLoader(this).scan()
        loaded.forEach(EngineRegistry::registerExternal)
        val hostVersion = runCatching {
            packageManager.getPackageInfo(packageName, 0).versionName
        }.getOrNull().orEmpty()
        DlcHost.attachAll(this, loaded, hostVersion)

        themeExtensions = loaded
            .filter { it.extension is ThemeProvider }
            .sortedBy { it.extension.id }
        iconExtensions = loaded
            .filter { it.extension is IconPackProvider }
            .sortedBy { it.extension.id }

        bindProviderSpinner(
            spinner = themeSpinner,
            extensions = themeExtensions,
            selectedId = preferences.selectedThemeProviderId,
            onSelected = { selected ->
                preferences.selectedThemeProviderId = selected?.extension?.id.orEmpty()
                ThemeManager.setProvider(selected?.extension as? ThemeProvider)
            },
        )
        bindProviderSpinner(
            spinner = iconSpinner,
            extensions = iconExtensions,
            selectedId = preferences.selectedIconProviderId,
            onSelected = { selected ->
                preferences.selectedIconProviderId = selected?.extension?.id.orEmpty()
                IconManager.setProvider(
                    selected?.extension as? IconPackProvider,
                    selected?.resources,
                )
            },
        )

        loadStatus.text = buildString {
            append(getString(R.string.extension_loaded, loaded.size))
            if (failures.isNotEmpty()) {
                append(" · ")
                append(getString(R.string.extension_failed, failures.size))
            }
        }
        renderPackages(loaded, failures)
    }

    private fun bindProviderSpinner(
        spinner: Spinner,
        extensions: List<LoadedExtension>,
        selectedId: String,
        onSelected: (LoadedExtension?) -> Unit,
    ) {
        bindingSelection = true
        val labels = mutableListOf(getString(R.string.extension_builtin))
        labels += extensions.map { it.extension.displayName.ifBlank { it.extension.id } }
        spinner.adapter = ArrayAdapter(
            this,
            android.R.layout.simple_spinner_item,
            labels,
        ).apply {
            setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item)
        }
        val selectedIndex = extensions.indexOfFirst { it.extension.id == selectedId }
        spinner.setSelection((selectedIndex + 1).coerceAtLeast(0), false)
        spinner.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(
                parent: AdapterView<*>?,
                view: View?,
                position: Int,
                id: Long,
            ) {
                if (bindingSelection) return
                onSelected(extensions.getOrNull(position - 1))
                loadStatus.text = getString(R.string.extension_restart_required)
            }

            override fun onNothingSelected(parent: AdapterView<*>?) = Unit
        }
        bindingSelection = false
    }

    private fun renderPackages(
        loaded: List<LoadedExtension>,
        failures: List<com.bubblelens.app.extension.ExtensionLoadFailure>,
    ) {
        packageList.removeAllViews()
        val grouped = loaded.groupBy { it.info.packageName }
        grouped.forEach { (packageName, extensions) ->
            val appInfo = runCatching {
                packageManager.getApplicationInfo(packageName, 0)
            }.getOrNull()
            val label = appInfo?.loadLabel(packageManager)?.toString() ?: packageName
            val types = extensions.map { typeLabel(it.extension) }.distinct().sorted()
            addPackageRow(
                title = "$label · ${extensions.first().info.versionName}",
                detail = packageName + "\n" + types.joinToString(" · "),
            )
        }
        failures.forEach { failure ->
            addPackageRow(
                title = failure.packageName,
                detail = failure.reason,
            )
        }
    }

    private fun addPackageRow(title: String, detail: String) {
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundResource(R.drawable.bg_panel)
            setPadding(dp(16), dp(14), dp(16), dp(14))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT,
            ).apply { bottomMargin = dp(10) }
        }
        card.addView(TextView(this).apply {
            text = title
            setTextColor(getColor(R.color.ink))
            textSize = 16f
            setTypeface(typeface, android.graphics.Typeface.BOLD)
        })
        card.addView(TextView(this).apply {
            text = detail
            setTextColor(getColor(R.color.ink_muted))
            textSize = 13f
            setPadding(0, dp(5), 0, 0)
        })
        packageList.addView(card)
    }

    private fun typeLabel(extension: com.bubblelens.api.BrigLinkExtension): String =
        when (extension) {
            is TranslationEngineProvider -> "Engine"
            is ThemeProvider -> "Theme"
            is IconPackProvider -> "Icon"
            is DlcModule -> "DLC"
            else -> extension.category
        }

    private fun dp(value: Int): Int =
        (value * resources.displayMetrics.density + 0.5f).toInt()
}
