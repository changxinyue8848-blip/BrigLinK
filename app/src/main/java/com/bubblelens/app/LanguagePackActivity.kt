package com.bubblelens.app

import android.os.Bundle
import android.os.SystemClock
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import com.bubblelens.app.settings.AppPreferences
import com.bubblelens.app.storage.StorageUsage
import com.bubblelens.app.translate.LanguageOption
import com.bubblelens.app.translate.MlKitModelManager
import com.bubblelens.app.translate.TranslationLanguages
import com.google.android.material.button.MaterialButton
import com.google.android.material.materialswitch.MaterialSwitch
import kotlinx.coroutines.launch
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import kotlinx.coroutines.cancelAndJoin

class LanguagePackActivity : AppCompatActivity() {
    private lateinit var preferences: AppPreferences
    private lateinit var manager: MlKitModelManager
    private lateinit var list: LinearLayout
    private lateinit var total: TextView
    private lateinit var status: TextView
    private lateinit var progressBar: ProgressBar
    private lateinit var wifiSwitch: MaterialSwitch
    private var downloaded = emptySet<String>()
    private var operationRunning = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_language_packs)
        preferences = AppPreferences(this)
        manager = MlKitModelManager()
        list = findViewById(R.id.packList)
        total = findViewById(R.id.packsTotal)
        status = findViewById(R.id.packsStatus)
        progressBar = findViewById(R.id.packsProgress)
        wifiSwitch = findViewById(R.id.wifiOnlySwitch)
        wifiSwitch.isChecked = preferences.wifiOnlyDownloads
        wifiSwitch.setOnCheckedChangeListener { _, checked ->
            preferences.wifiOnlyDownloads = checked
        }
        refreshPacks()
    }

    private fun refreshPacks() {
        lifecycleScope.launch {
            try {
                downloaded = manager.downloadedLanguageCodes()
                renderPacks()
            } catch (error: Exception) {
                showStatus(getString(R.string.pack_operation_failed, error.message ?: "unknown"))
            }
        }
    }

    private fun renderPacks() {
        val measuredTotal = TranslationLanguages.targetOptions.sumOf {
            preferences.measuredPackBytes(it.mlKitCode)
        }
        total.text = getString(
            R.string.packs_total,
            downloaded.size,
            StorageUsage.format(APPROXIMATE_MODEL_BYTES * downloaded.size),
            StorageUsage.format(measuredTotal),
        )
        list.removeAllViews()
        TranslationLanguages.targetOptions.forEach { language ->
            list.addView(createPackRow(language))
        }
    }

    private fun createPackRow(language: LanguageOption): View {
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(14), dp(16), dp(14))
            setBackgroundResource(R.drawable.bg_panel)
            val params = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT,
            )
            params.bottomMargin = dp(10)
            layoutParams = params
        }

        val isDownloaded = language.mlKitCode in downloaded
        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        header.addView(TextView(this).apply {
            text = language.label(this@LanguagePackActivity)
            setTextColor(ContextCompat.getColor(context, R.color.ink))
            textSize = 17f
            setTypeface(typeface, android.graphics.Typeface.BOLD)
        }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        header.addView(TextView(this).apply {
            text = getString(
                if (isDownloaded) R.string.pack_downloaded else R.string.pack_not_downloaded,
            )
            setTextColor(ContextCompat.getColor(
                this@LanguagePackActivity,
                if (isDownloaded) R.color.accent else R.color.ink_muted,
            ))
            textSize = 13f
        })
        card.addView(header)

        val measured = preferences.measuredPackBytes(language.mlKitCode)
        card.addView(TextView(this).apply {
            text = if (measured > 0) {
                getString(R.string.pack_size_line, StorageUsage.format(measured))
            } else {
                getString(R.string.pack_size_unmeasured)
            }
            setTextColor(ContextCompat.getColor(context, R.color.ink_muted))
            textSize = 13f
            setPadding(0, dp(7), 0, dp(10))
        })

        val action = MaterialButton(this).apply {
            text = getString(if (isDownloaded) R.string.pack_delete else R.string.pack_download)
            isAllCaps = false
            setOnClickListener {
                if (!operationRunning) {
                    if (isDownloaded) deletePack(language) else downloadPack(language)
                }
            }
        }
        card.addView(action)
        return card
    }

    private fun downloadPack(language: LanguageOption) {
        operationRunning = true
        showStatus(getString(R.string.packs_downloading))
        progressBar.visibility = View.VISIBLE
        progressBar.isIndeterminate = false
        progressBar.progress = 2
        lifecycleScope.launch {
            var monitor: kotlinx.coroutines.Job? = null
            try {
                val startedAt = SystemClock.elapsedRealtime()
                val before = StorageUsage.appDataBytes(this@LanguagePackActivity)
                monitor = launch {
                    while (isActive) {
                        val growth = (
                            StorageUsage.appDataBytes(this@LanguagePackActivity) - before
                            ).coerceAtLeast(0)
                        val storagePercent = (
                            growth * 100 / APPROXIMATE_MODEL_BYTES
                            ).coerceIn(0L, MAX_ESTIMATED_PERCENT.toLong()).toInt()
                        val elapsedPercent = (
                            (SystemClock.elapsedRealtime() - startedAt) * 100 /
                                ESTIMATED_DOWNLOAD_MILLIS
                            ).coerceIn(
                                MIN_ESTIMATED_PERCENT.toLong(),
                                MAX_ESTIMATED_PERCENT.toLong(),
                            )
                            .toInt()
                        val percent = maxOf(storagePercent, elapsedPercent)
                        progressBar.progress = percent
                        showStatus(
                            getString(R.string.packs_downloading_progress, percent),
                        )
                        delay(500)
                    }
                }
                manager.download(language.mlKitCode, preferences.wifiOnlyDownloads)
                monitor?.cancelAndJoin()
                val after = StorageUsage.appDataBytes(this@LanguagePackActivity)
                val growth = (after - before).coerceAtLeast(0)
                preferences.setMeasuredPackBytes(language.mlKitCode, growth)
                downloaded = manager.downloadedLanguageCodes()
                showStatus(
                    getString(
                        R.string.pack_downloaded_notice,
                        language.label(this@LanguagePackActivity),
                        StorageUsage.format(growth),
                    ),
                )
                progressBar.isIndeterminate = false
                progressBar.progress = 100
                delay(700)
                renderPacks()
            } catch (error: Exception) {
                monitor?.cancelAndJoin()
                showStatus(
                    getString(R.string.pack_operation_failed, error.message ?: "unknown"),
                )
            } finally {
                progressBar.visibility = View.GONE
                operationRunning = false
            }
        }
    }

    private fun deletePack(language: LanguageOption) {
        operationRunning = true
        lifecycleScope.launch {
            try {
                manager.delete(language.mlKitCode)
                preferences.setMeasuredPackBytes(language.mlKitCode, 0)
                downloaded = manager.downloadedLanguageCodes()
                showStatus(
                    getString(R.string.pack_deleted_notice, language.label(this@LanguagePackActivity)),
                )
                renderPacks()
            } catch (error: Exception) {
                showStatus(
                    getString(R.string.pack_operation_failed, error.message ?: "unknown"),
                )
            } finally {
                operationRunning = false
            }
        }
    }

    private fun showStatus(message: String) {
        status.visibility = View.VISIBLE
        status.text = message
    }

    private fun dp(value: Int): Int =
        (value * resources.displayMetrics.density + 0.5f).toInt()

    private companion object {
        const val APPROXIMATE_MODEL_BYTES = 30L * 1024 * 1024
        const val ESTIMATED_DOWNLOAD_MILLIS = 90_000L
        const val MIN_ESTIMATED_PERCENT = 2
        const val MAX_ESTIMATED_PERCENT = 95
    }
}
