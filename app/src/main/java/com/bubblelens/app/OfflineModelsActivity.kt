package com.bubblelens.app

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.work.WorkInfo
import androidx.work.WorkManager
import com.bubblelens.app.settings.AppPreferences
import com.bubblelens.app.storage.StorageUsage
import com.bubblelens.app.translate.offline.ModelDownloadWorker
import com.bubblelens.app.translate.offline.ModelImportWorker
import com.bubblelens.app.translate.offline.OfflineModelCatalog
import com.bubblelens.app.translate.offline.OfflineModelPack
import com.bubblelens.app.translate.offline.OfflineModelRepository
import com.google.android.material.button.MaterialButton
import com.google.android.material.materialswitch.MaterialSwitch
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class OfflineModelsActivity : AppCompatActivity() {
    private lateinit var repository: OfflineModelRepository
    private lateinit var preferences: AppPreferences
    private lateinit var list: LinearLayout
    private lateinit var activeLabel: TextView
    private lateinit var status: TextView
    private lateinit var workManager: WorkManager
    private lateinit var autoModelButton: MaterialButton
    private lateinit var mlKitButton: MaterialButton
    private val rows = mutableListOf<PackRow>()
    private var pendingImportPack: OfflineModelPack? = null

    private val importLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri ->
        val pack = pendingImportPack ?: return@registerForActivityResult
        if (uri == null) return@registerForActivityResult
        contentResolver.takePersistableUriPermission(
            uri,
            Intent.FLAG_GRANT_READ_URI_PERMISSION,
        )
        ModelImportWorker.enqueue(this, pack.id, uri)
        showStatus(getString(R.string.model_importing))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_offline_models)
        repository = OfflineModelRepository(this)
        preferences = AppPreferences(this)
        workManager = WorkManager.getInstance(this)
        list = findViewById(R.id.offlineModelList)
        activeLabel = findViewById(R.id.activeOfflineModel)
        status = findViewById(R.id.offlineModelsStatus)
        autoModelButton = findViewById(R.id.useAutoModelButton)
        mlKitButton = findViewById(R.id.useMlKitButton)
        val wifi = findViewById<MaterialSwitch>(R.id.offlineWifiOnlySwitch)
        wifi.isChecked = preferences.wifiOnlyDownloads
        wifi.setOnCheckedChangeListener { _, checked ->
            preferences.wifiOnlyDownloads = checked
        }
        mlKitButton.setOnClickListener {
            repository.selectMlKit()
            renderActiveModel()
            showStatus(getString(R.string.model_selected, "ML Kit"))
        }
        autoModelButton.setOnClickListener {
            repository.selectAuto()
            renderActiveModel()
            showStatus(getString(R.string.use_auto_model))
        }

        OfflineModelCatalog.packs.forEach { pack ->
            val row = createRow(pack)
            rows += row
            list.addView(row.root)
        }
        renderActiveModel()
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                while (isActive) {
                    refreshStates()
                    delay(1_000)
                }
            }
        }
    }

    private fun createRow(pack: OfflineModelPack): PackRow {
        val root = LayoutInflater.from(this).inflate(R.layout.item_offline_model, list, false)
        val row = PackRow(
            pack = pack,
            root = root,
            title = root.findViewById(R.id.modelTitle),
            status = root.findViewById(R.id.modelStatus),
            meta = root.findViewById(R.id.modelMeta),
            use = root.findViewById(R.id.useModelButton),
            secondary = root.findViewById(R.id.modelSecondaryButton),
            source = root.findViewById(R.id.modelSourceButton),
            delete = root.findViewById(R.id.modelDeleteButton),
            importButton = root.findViewById(R.id.modelImportButton),
        )
        row.title.text = pack.title
        row.meta.text = getString(R.string.model_license, pack.licenseLabel)
        row.use.setOnClickListener {
            if (!repository.isInstalled(pack)) {
                showStatus(getString(R.string.model_required_but_missing))
            } else {
                repository.select(pack)
                renderActiveModel()
                showStatus(getString(R.string.model_selected, pack.title))
            }
        }
        row.source.setOnClickListener {
            startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(pack.sourceUrl)))
        }
        row.delete.setOnClickListener {
            confirmDelete(pack)
        }
        row.secondary.setOnClickListener {
            lifecycleScope.launch {
                val installed = repository.isInstalled(pack)
                val active = withContext(Dispatchers.IO) { activeWork(pack.id) }
                if (active) {
                    ModelDownloadWorker.cancel(this@OfflineModelsActivity, pack.id)
                } else if (!installed) {
                    if (pack.requiresLicenseAcceptance &&
                        !repository.hasAcceptedNllbLicense()
                    ) {
                        confirmNllbLicense(pack.sourceUrl) { startDownload(pack) }
                    } else {
                        startDownload(pack)
                    }
                }
            }
        }
        row.importButton.setOnClickListener {
            confirmNllbImport(pack)
        }
        return row
    }

    private suspend fun refreshStates() {
        val states = withContext(Dispatchers.IO) {
            rows.associate { row ->
                row.pack.id to (
                    workManager.getWorkInfosForUniqueWork(
                        ModelDownloadWorker.workName(row.pack.id),
                    ).get() +
                        workManager.getWorkInfosForUniqueWork(
                            ModelImportWorker.workName(row.pack.id),
                        ).get()
                    )
            }
        }
        rows.forEach { row ->
            val installed = repository.isInstalled(row.pack)
            val work = states[row.pack.id]
                ?.filter { !it.state.isFinished }
                ?.maxByOrNull { it.runAttemptCount }
                ?: states[row.pack.id]?.maxByOrNull { it.runAttemptCount }
            val active = work?.state == WorkInfo.State.ENQUEUED ||
                work?.state == WorkInfo.State.RUNNING ||
                work?.state == WorkInfo.State.BLOCKED
            row.use.isEnabled = installed
            row.delete.isEnabled = installed
            row.importButton.visibility =
                if (row.pack.userImport) View.VISIBLE else View.GONE
            val phase = work?.progress?.getString(ModelDownloadWorker.KEY_PHASE)
            val source = work?.progress?.getString(ModelDownloadWorker.KEY_SOURCE)
            row.status.text = when {
                active && phase == ModelDownloadWorker.PHASE_PROBE ->
                    getString(R.string.model_testing_source, source ?: "source")
                active && phase == ModelDownloadWorker.PHASE_SOURCE_SELECTED ->
                    getString(R.string.model_source_selected, source ?: "source")
                active && phase == ModelDownloadWorker.PHASE_FAILED ->
                    getString(R.string.model_sources_failed)
                active && row.pack.userImport && phase == null ->
                    getString(R.string.model_importing)
                active -> getString(
                    R.string.model_downloading,
                    work?.progress?.getInt(ModelDownloadWorker.KEY_PROGRESS, 0) ?: 0,
                )
                installed -> getString(
                    R.string.model_installed,
                    StorageUsage.format(repository.installedSize(row.pack)),
                )
                work?.state == WorkInfo.State.FAILED -> getString(
                    R.string.model_download_failed,
                    work.outputData.getString(ModelDownloadWorker.KEY_ERROR)
                        ?: work.outputData.getString(ModelImportWorker.KEY_ERROR)
                        ?: "unknown",
                )
                else -> getString(
                    R.string.model_not_installed,
                    if (row.pack.estimatedBytes > 0) {
                        StorageUsage.format(row.pack.estimatedBytes)
                    } else {
                        "—"
                    },
                )
            }
            row.secondary.text = when {
                active -> getString(R.string.cancel_model_download)
                !installed -> getString(R.string.download_model)
                else -> getString(R.string.download_model)
            }
            row.secondary.visibility = if (installed && !active) {
                View.GONE
            } else {
                View.VISIBLE
            }
        }
        updateSelectionStyles()
    }

    private fun renderActiveModel() {
        val id = repository.activeOfflineModelId()
        val resolved = if (id == OfflineModelCatalog.AUTO_ID) {
            repository.resolveForLanguagePair(
                preferences.sourceLanguage,
                preferences.targetLanguage,
            )
        } else {
            OfflineModelCatalog.byId(id)
        }
        val name = if (id == OfflineModelCatalog.AUTO_ID && resolved != null) {
            getString(R.string.auto_active_model, resolved.title)
        } else {
            resolved?.title ?: getString(R.string.mlkit_built_in)
        }
        activeLabel.text = getString(R.string.offline_active_model, name)
        updateSelectionStyles()
    }

    private fun updateSelectionStyles() {
        val activeId = repository.activeOfflineModelId()
        val resolved = repository.resolveForLanguagePair(
            preferences.sourceLanguage,
            preferences.targetLanguage,
        )
        val selectedPackId = when {
            activeId == OfflineModelCatalog.AUTO_ID -> resolved?.id
            activeId == OfflineModelCatalog.ML_KIT_ID -> null
            else -> activeId
        }
        rows.forEach { row ->
            val selected = row.pack.id == selectedPackId
            row.root.setBackgroundResource(
                if (selected) R.drawable.bg_panel_selected else R.drawable.bg_panel,
            )
            row.title.setTextColor(
                ContextCompat.getColor(
                    this,
                    if (selected) R.color.accent else R.color.ink,
                ),
            )
            row.use.text = getString(
                if (selected) R.string.model_in_use else R.string.use_this_model,
            )
            row.use.backgroundTintList = android.content.res.ColorStateList.valueOf(
                ContextCompat.getColor(this, if (selected) R.color.ink else R.color.white),
            )
            row.use.setTextColor(
                ContextCompat.getColor(this, if (selected) R.color.white else R.color.ink),
            )
            row.use.strokeWidth = if (selected) 0 else resources.displayMetrics.density.toInt()
        }
        styleChoiceButton(autoModelButton, activeId == OfflineModelCatalog.AUTO_ID)
        styleChoiceButton(
            mlKitButton,
            activeId == OfflineModelCatalog.ML_KIT_ID ||
                (activeId == OfflineModelCatalog.AUTO_ID && resolved == null),
        )
    }

    private fun styleChoiceButton(button: MaterialButton, selected: Boolean) {
        button.backgroundTintList = android.content.res.ColorStateList.valueOf(
            if (selected) {
                ContextCompat.getColor(this, R.color.accent)
            } else {
                android.graphics.Color.TRANSPARENT
            },
        )
        button.setTextColor(
            ContextCompat.getColor(
                this,
                if (selected) R.color.white else R.color.accent,
            ),
        )
    }

    private fun confirmDelete(pack: OfflineModelPack) {
        AlertDialog.Builder(this)
            .setMessage(getString(R.string.delete_model) + ": " + pack.title)
            .setNegativeButton(R.string.cancel_action, null)
            .setPositiveButton(R.string.delete_model) { _, _ ->
                repository.delete(pack)
                if (repository.activeOfflineModelId() == pack.id) {
                    repository.selectMlKit()
                    renderActiveModel()
                }
            }
            .show()
    }

    private fun confirmNllbImport(pack: OfflineModelPack) {
        if (repository.hasAcceptedNllbLicense()) {
            pendingImportPack = pack
            importLauncher.launch(arrayOf("application/zip", "application/octet-stream"))
            return
        }
        confirmNllbLicense(pack.sourceUrl) {
            pendingImportPack = pack
            importLauncher.launch(arrayOf("application/zip", "application/octet-stream"))
        }
    }

    private fun confirmNllbLicense(sourceUrl: String, onAccept: () -> Unit) {
        AlertDialog.Builder(this)
            .setTitle(R.string.nllb_license_title)
            .setMessage(R.string.nllb_license_body)
            .setNeutralButton(R.string.open_model_page) { _, _ ->
                startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(sourceUrl)))
            }
            .setNegativeButton(R.string.cancel_action, null)
            .setPositiveButton(R.string.continue_action) { _, _ ->
                repository.markNllbLicenseAccepted()
                onAccept()
            }
            .show()
    }

    private fun startDownload(pack: OfflineModelPack) {
        ModelDownloadWorker.enqueue(this, pack)
        showStatus(getString(R.string.model_downloading, 0))
    }

    private fun activeWork(packId: String): Boolean {
        val download = workManager.getWorkInfosForUniqueWork(
            ModelDownloadWorker.workName(packId),
        ).get()
        val import = workManager.getWorkInfosForUniqueWork(
            ModelImportWorker.workName(packId),
        ).get()
        return (download + import).any { !it.state.isFinished }
    }

    private fun showStatus(message: String) {
        status.visibility = View.VISIBLE
        status.text = message
    }

    private data class PackRow(
        val pack: OfflineModelPack,
        val root: View,
        val title: TextView,
        val status: TextView,
        val meta: TextView,
        val use: MaterialButton,
        val secondary: MaterialButton,
        val source: MaterialButton,
        val delete: MaterialButton,
        val importButton: MaterialButton,
    )
}
