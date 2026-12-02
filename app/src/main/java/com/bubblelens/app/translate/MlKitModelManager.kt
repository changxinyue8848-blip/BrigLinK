package com.bubblelens.app.translate

import com.bubblelens.app.ocr.awaitTask
import com.google.mlkit.common.model.DownloadConditions
import com.google.mlkit.common.model.RemoteModelManager
import com.google.mlkit.nl.translate.TranslateRemoteModel

class MlKitModelManager {
    private val manager = RemoteModelManager.getInstance()

    suspend fun downloadedLanguageCodes(): Set<String> {
        val models = manager.getDownloadedModels(TranslateRemoteModel::class.java).awaitTask()
        return models.mapTo(linkedSetOf()) { it.language }
    }

    suspend fun download(languageCode: String, wifiOnly: Boolean) {
        val builder = DownloadConditions.Builder()
        if (wifiOnly) builder.requireWifi()
        val model = TranslateRemoteModel.Builder(languageCode).build()
        manager.download(model, builder.build()).awaitTask()
    }

    suspend fun delete(languageCode: String) {
        val model = TranslateRemoteModel.Builder(languageCode).build()
        manager.deleteDownloadedModel(model).awaitTask()
    }
}
