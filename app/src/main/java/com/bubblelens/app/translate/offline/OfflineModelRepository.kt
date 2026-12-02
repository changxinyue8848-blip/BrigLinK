package com.bubblelens.app.translate.offline

import android.content.Context
import com.bubblelens.app.settings.AppPreferences
import java.io.File

class OfflineModelRepository(private val context: Context) {
    private val preferences = AppPreferences(context)

    fun modelDirectory(pack: OfflineModelPack): File =
        File(context.filesDir, "offline_models/${pack.id}")

    fun isInstalled(pack: OfflineModelPack): Boolean {
        val directory = modelDirectory(pack)
        return pack.requiredFiles.all { name -> isValidFile(File(directory, name)) }
    }

    fun installedSize(pack: OfflineModelPack): Long {
        val directory = modelDirectory(pack)
        if (!directory.exists()) return 0
        return directory.walkTopDown()
            .filter { it.isFile }
            .sumOf { it.length() }
    }

    fun activeOfflineModelId(): String = preferences.offlineModelId

    fun select(pack: OfflineModelPack) {
        preferences.offlineModelId = pack.id
        if (pack.backend == OfflineBackend.OPUS_MT) {
            pack.sourceCode?.let { preferences.sourceLanguage = it }
            pack.targetCode?.let { preferences.targetLanguage = it }
        }
    }

    fun selectMlKit() {
        preferences.offlineModelId = OfflineModelCatalog.ML_KIT_ID
    }

    fun selectAuto() {
        preferences.offlineModelId = OfflineModelCatalog.AUTO_ID
    }

    fun resolveForLanguagePair(
        sourceCode: String,
        targetCode: String,
    ): OfflineModelPack? {
        val activeId = activeOfflineModelId()
        if (activeId != OfflineModelCatalog.AUTO_ID) {
            return OfflineModelCatalog.byId(activeId)
        }
        val opus = OfflineModelCatalog.packs.firstOrNull {
            it.backend == OfflineBackend.OPUS_MT &&
                it.sourceCode == sourceCode &&
                it.targetCode == targetCode &&
                isInstalled(it)
        }
        if (opus != null) return opus
        return OfflineModelCatalog.packs.firstOrNull {
            it.backend == OfflineBackend.M2M_100 && isInstalled(it)
        }
    }

    fun delete(pack: OfflineModelPack): Boolean =
        modelDirectory(pack).deleteRecursively()

    fun markNllbLicenseAccepted() {
        preferences.nllbLicenseAccepted = true
    }

    fun hasAcceptedNllbLicense(): Boolean = preferences.nllbLicenseAccepted

    companion object {
        internal fun isValidFile(file: File): Boolean {
            if (!file.isFile) return false
            return when (file.name) {
                "encoder_model.onnx", "decoder_model_merged.onnx" -> file.length() > 1_000_000
                "tokenizer.json", "config.json", "generation_config.json" -> file.length() > 0
                else -> file.length() > 0
            }
        }
    }
}
