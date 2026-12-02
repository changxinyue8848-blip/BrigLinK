package com.bubblelens.app

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.media.projection.MediaProjectionManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.View
import android.widget.AdapterView
import android.widget.ArrayAdapter
import android.widget.Spinner
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.content.ContextCompat
import androidx.core.os.LocaleListCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.bubblelens.app.capture.CaptureServiceState
import com.bubblelens.app.settings.AppPreferences
import com.bubblelens.app.storage.StorageUsage
import com.bubblelens.app.translate.MlKitTranslator
import com.bubblelens.app.translate.TranslationLanguages
import com.google.android.material.button.MaterialButton
import kotlinx.coroutines.launch

class MainActivity : AppCompatActivity() {
    private lateinit var preferences: AppPreferences
    private lateinit var sessionButton: MaterialButton
    private lateinit var overlayStatus: TextView
    private lateinit var notificationStatus: TextView
    private lateinit var sessionStatus: TextView
    private lateinit var packStatus: TextView
    private lateinit var downloadPacksButton: MaterialButton
    private lateinit var sourceSpinner: Spinner
    private lateinit var targetSpinner: Spinner
    private lateinit var appLanguageSpinner: Spinner
    private var serviceRunning = false
    private var notificationPermissionRequestedForSession = false

    private val overlaySettingsLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult(),
    ) {
        refreshPermissionStatus()
        if (!canDrawOverlays()) {
            toast(getString(R.string.overlay_permission_required))
        }
    }

    private val notificationPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) {
        refreshPermissionStatus()
        if (notificationPermissionRequestedForSession) {
            notificationPermissionRequestedForSession = false
            requestScreenCapture()
        }
    }

    private val screenCaptureLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult(),
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK && result.data != null) {
            CaptureService.start(this, result.resultCode, result.data!!)
        } else {
            toast(getString(R.string.screen_capture_denied))
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)
        preferences = AppPreferences(this)

        sessionButton = findViewById(R.id.sessionButton)
        overlayStatus = findViewById(R.id.overlayPermissionStatus)
        notificationStatus = findViewById(R.id.notificationPermissionStatus)
        sessionStatus = findViewById(R.id.sessionStatus)
        packStatus = findViewById(R.id.packStatus)
        downloadPacksButton = findViewById(R.id.downloadPacksButton)
        sourceSpinner = findViewById(R.id.sourceLanguageSpinner)
        targetSpinner = findViewById(R.id.targetLanguageSpinner)
        appLanguageSpinner = findViewById(R.id.appLanguageSpinner)

        setupAppLanguageSelector()
        setupLanguageSelectors()
        findViewById<View>(R.id.permissionsButton).setOnClickListener {
            openOverlayPermission()
            requestNotificationPermissionIfNeeded()
        }
        sessionButton.setOnClickListener {
            if (serviceRunning) CaptureService.stop(this) else requestStartFlow()
        }
        downloadPacksButton.setOnClickListener { downloadCurrentPacks() }
        findViewById<View>(R.id.extensionsButton).setOnClickListener {
            startActivity(Intent(this, ExtensionsActivity::class.java))
        }
        findViewById<View>(R.id.managePacksButton).setOnClickListener {
            startActivity(Intent(this, LanguagePackActivity::class.java))
        }
        findViewById<View>(R.id.engineSettingsButton).setOnClickListener {
            startActivity(Intent(this, TranslationSettingsActivity::class.java))
        }
        findViewById<View>(R.id.offlineModelsButton).setOnClickListener {
            startActivity(Intent(this, OfflineModelsActivity::class.java))
        }

        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                CaptureServiceState.running.collect { running ->
                    serviceRunning = running
                    renderSessionState()
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        refreshPermissionStatus()
        renderSessionState()
    }

    private fun setupLanguageSelectors() {
        val sourceLabels = TranslationLanguages.sourceOptions.map { it.label(this) }
        val targetLabels = TranslationLanguages.targetOptions.map { it.label(this) }
        sourceSpinner.adapter = simpleAdapter(sourceLabels)
        targetSpinner.adapter = simpleAdapter(targetLabels)

        val sourceIndex = TranslationLanguages.sourceOptions.indexOfFirst {
            it.mlKitCode == preferences.sourceLanguage
        }.coerceAtLeast(0)
        val targetIndex = TranslationLanguages.targetOptions.indexOfFirst {
            it.mlKitCode == preferences.targetLanguage
        }.coerceAtLeast(0)
        sourceSpinner.setSelection(sourceIndex, false)
        targetSpinner.setSelection(targetIndex, false)

        sourceSpinner.onItemSelectedListener = languageSelectionListener { position ->
            preferences.sourceLanguage = TranslationLanguages.sourceOptions[position].mlKitCode
        }
        targetSpinner.onItemSelectedListener = languageSelectionListener { position ->
            preferences.targetLanguage = TranslationLanguages.targetOptions[position].mlKitCode
        }
    }

    private fun setupAppLanguageSelector() {
        val tags = listOf("", "zh-CN", "en", "ja", "ko", "es", "fr", "ru", "ar", "pt", "de")
        val labels = listOf(
            getString(R.string.app_language_system),
            getString(R.string.app_language_chinese),
            getString(R.string.app_language_english),
            getString(R.string.app_language_japanese),
            getString(R.string.app_language_korean),
            getString(R.string.app_language_spanish),
            getString(R.string.app_language_french),
            getString(R.string.app_language_russian),
            getString(R.string.app_language_arabic),
            getString(R.string.app_language_portuguese),
            getString(R.string.app_language_german),
        )
        appLanguageSpinner.adapter = simpleAdapter(labels)
        val selected = tags.indexOf(preferences.appLanguageTag).coerceAtLeast(0)
        appLanguageSpinner.setSelection(selected, false)
        appLanguageSpinner.onItemSelectedListener = languageSelectionListener { position ->
            preferences.appLanguageTag = tags[position]
            val locales = if (tags[position].isBlank()) {
                LocaleListCompat.getEmptyLocaleList()
            } else {
                LocaleListCompat.forLanguageTags(tags[position])
            }
            AppCompatDelegate.setApplicationLocales(locales)
        }
    }

    private fun simpleAdapter(labels: List<String>) = ArrayAdapter(
        this,
        android.R.layout.simple_spinner_item,
        labels,
    ).apply {
        setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item)
    }

    private fun languageSelectionListener(onSelected: (Int) -> Unit) =
        object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(
                parent: AdapterView<*>?,
                view: View?,
                position: Int,
                id: Long,
            ) = onSelected(position)

            override fun onNothingSelected(parent: AdapterView<*>?) = Unit
        }

    private fun requestStartFlow() {
        if (!canDrawOverlays()) {
            toast(getString(R.string.overlay_permission_required))
            openOverlayPermission()
            return
        }
        if (needsNotificationPermission()) {
            notificationPermissionRequestedForSession = true
            requestNotificationPermissionIfNeeded()
        } else {
            requestScreenCapture()
        }
    }

    private fun requestScreenCapture() {
        val manager = getSystemService(MediaProjectionManager::class.java)
        screenCaptureLauncher.launch(manager.createScreenCaptureIntent())
    }

    private fun openOverlayPermission() {
        val intent = Intent(
            Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
            Uri.parse("package:$packageName"),
        )
        overlaySettingsLauncher.launch(intent)
    }

    private fun requestNotificationPermissionIfNeeded() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            needsNotificationPermission()
        ) {
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    private fun needsNotificationPermission(): Boolean =
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.POST_NOTIFICATIONS,
            ) != PackageManager.PERMISSION_GRANTED

    private fun canDrawOverlays(): Boolean = Settings.canDrawOverlays(this)

    private fun refreshPermissionStatus() {
        overlayStatus.text = if (canDrawOverlays()) {
            getString(R.string.overlay_permission_granted)
        } else {
            getString(R.string.overlay_permission_missing)
        }
        notificationStatus.text = if (!needsNotificationPermission()) {
            getString(R.string.notification_permission_granted)
        } else {
            getString(R.string.notification_permission_missing)
        }
    }

    private fun renderSessionState() {
        sessionStatus.text = getString(
            if (serviceRunning) R.string.session_running else R.string.session_stopped,
        )
        sessionButton.text = getString(
            if (serviceRunning) R.string.stop_session else R.string.start_session,
        )
    }

    private fun downloadCurrentPacks() {
        val source = preferences.sourceLanguage
        val target = preferences.targetLanguage
        downloadPacksButton.isEnabled = false
        packStatus.visibility = View.VISIBLE
        packStatus.text = getString(R.string.packs_downloading)
        lifecycleScope.launch {
            try {
                val before = StorageUsage.appDataBytes(applicationContext)
                MlKitTranslator(applicationContext, source, target).use { translator ->
                    translator.prepare()
                }
                val growth = (
                    StorageUsage.appDataBytes(applicationContext) - before
                    ).coerceAtLeast(0)
                if (growth > 0) {
                    preferences.setMeasuredPackBytes(target, growth)
                }
                packStatus.text = getString(R.string.packs_ready)
            } catch (error: Exception) {
                packStatus.text = getString(
                    R.string.packs_failed,
                    error.message ?: getString(R.string.network_storage_error),
                )
            } finally {
                downloadPacksButton.isEnabled = true
            }
        }
    }

    private fun toast(message: String) {
        Toast.makeText(this, message, Toast.LENGTH_LONG).show()
    }
}
