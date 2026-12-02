package com.bubblelens.app.translate.offline

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.Uri
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.Data
import androidx.work.ExistingWorkPolicy
import androidx.work.ForegroundInfo
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.bubblelens.app.OfflineModelsActivity
import com.bubblelens.app.R
import com.bubblelens.app.network.NetworkRoute
import com.bubblelens.app.settings.AppPreferences
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.TimeUnit
import java.util.zip.ZipInputStream
import okhttp3.Request

class ModelDownloadWorker(
    context: Context,
    params: WorkerParameters,
) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val packId = inputData.getString(KEY_PACK_ID) ?: return Result.failure()
        val pack = OfflineModelCatalog.byId(packId) ?: return Result.failure()
        val repository = OfflineModelRepository(applicationContext)
        val directory = repository.modelDirectory(pack).apply { mkdirs() }
        return try {
            val sourceOrder = probeAndOrderSources(pack)
            if (sourceOrder.isEmpty()) {
                setProgress(workDataOf(KEY_PHASE to PHASE_FAILED))
                setForeground(
                    progressNotification(
                        pack.title,
                        applicationContext.getString(R.string.model_sources_failed),
                        0,
                    ),
                )
            }
            pack.files.forEachIndexed { index, file ->
                val destination = File(directory, file.outputName)
                if (!OfflineModelRepository.isValidFile(destination)) {
                    val candidates = file.downloadUrls()
                    val orderedUrls = sourceOrder.mapNotNull(candidates::getOrNull)
                        .ifEmpty { candidates }
                    download(
                        orderedUrls,
                        destination,
                        file.sha256,
                    ) { downloaded, total ->
                        val percent = ((index * 100f + if (total > 0) {
                            downloaded.toFloat() / total * 100f
                        } else {
                            0f
                        }) / pack.files.size).toInt().coerceIn(0, 100)
                        val status = applicationContext.getString(
                            R.string.model_downloading,
                            percent,
                        )
                        setProgress(
                            workDataOf(KEY_PROGRESS to percent, KEY_PHASE to PHASE_DOWNLOAD),
                        )
                        setForeground(progressNotification(pack.title, status, percent))
                    }
                }
            }
            if (pack.requiredFiles.any {
                    !OfflineModelRepository.isValidFile(File(directory, it))
                }
            ) {
                Result.failure(workDataOf(KEY_ERROR to "Downloaded model is incomplete"))
            } else {
                Result.success(workDataOf(KEY_PROGRESS to 100))
            }
        } catch (error: Exception) {
            Result.failure(workDataOf(KEY_ERROR to (error.message ?: error.javaClass.simpleName)))
        }
    }

    private suspend fun probeAndOrderSources(pack: OfflineModelPack): List<Int> {
        val representative = pack.files.firstOrNull {
            it.outputName == "encoder_model.onnx"
        } ?: pack.files.firstOrNull() ?: return emptyList()
        val urls = representative.downloadUrls()
        if (urls.isEmpty()) return emptyList()

        val client = NetworkRoute(applicationContext).client()
            .newBuilder()
            .callTimeout(6, TimeUnit.SECONDS)
            .build()
        val sourceLabels = urls.joinToString(" / ") { sourceLabel(it) }
        setProgress(
            workDataOf(
                KEY_PHASE to PHASE_PROBE,
                KEY_SOURCE to sourceLabels,
                KEY_PROGRESS to 0,
            ),
        )
        setForeground(
            progressNotification(
                pack.title,
                applicationContext.getString(R.string.model_testing_source, sourceLabels),
                0,
            ),
        )
        val results = coroutineScope {
            urls.mapIndexed { index, url ->
                async(Dispatchers.IO) {
                    index to probeSource(client, url)
                }
            }.awaitAll().filter { it.second != null }
                .map { it.first to it.second!! }
        }
        val ordered = results.sortedByDescending { it.second }.map { it.first }
        val selected = ordered.firstOrNull()
        if (selected != null) {
            val source = sourceLabel(urls[selected])
            setProgress(
                workDataOf(
                    KEY_PHASE to PHASE_SOURCE_SELECTED,
                    KEY_SOURCE to source,
                    KEY_PROGRESS to 0,
                ),
            )
            setForeground(
                progressNotification(
                    pack.title,
                    applicationContext.getString(R.string.model_source_selected, source),
                    0,
                ),
            )
        }
        return ordered
    }

    private fun probeSource(client: okhttp3.OkHttpClient, url: String): Double? {
        val request = Request.Builder()
            .url(url)
            .header("User-Agent", "BrigLinK/0.5")
            .header("Range", "bytes=0-$PROBE_BYTES")
            .get()
            .build()
        val started = System.nanoTime()
        return runCatching {
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) error("HTTP ${response.code}")
                val stream = response.body?.byteStream() ?: error("Empty response")
                val buffer = ByteArray(64 * 1024)
                var readTotal = 0
                while (readTotal < PROBE_BYTES) {
                    val read = stream.read(buffer, 0, minOf(buffer.size, PROBE_BYTES - readTotal))
                    if (read < 0) break
                    readTotal += read
                }
                if (readTotal <= 0) error("No bytes in probe")
                val elapsedMs = maxOf(1L, (System.nanoTime() - started) / 1_000_000)
                readTotal.toDouble() / elapsedMs
            }
        }.getOrNull()
    }

    private fun sourceLabel(url: String): String {
        val host = runCatching { Uri.parse(url).host }.getOrNull().orEmpty()
        return when {
            host.contains("hf-mirror", ignoreCase = true) -> "HF Mirror"
            host.contains("huggingface", ignoreCase = true) -> "Hugging Face"
            host.isBlank() -> "source"
            else -> host
        }
    }

    private suspend fun download(
        urls: List<String>,
        destination: File,
        expectedSha256: String?,
        onProgress: suspend (Long, Long) -> Unit,
    ) = withContext(Dispatchers.IO) {
        var lastError: Exception? = null
        for (url in urls) {
            try {
                downloadFromUrl(url, destination, expectedSha256, onProgress)
                return@withContext
            } catch (error: Exception) {
                lastError = error
            }
        }
        throw lastError ?: IllegalStateException("No download URL available")
    }

    private suspend fun downloadFromUrl(
        url: String,
        destination: File,
        expectedSha256: String?,
        onProgress: suspend (Long, Long) -> Unit,
    ) = withContext(Dispatchers.IO) {
        val temp = File(destination.parentFile, "${destination.name}.part")
        val request = Request.Builder()
            .url(url)
            .header("User-Agent", "BrigLinK/0.4")
            .get()
            .build()
        try {
            NetworkRoute(applicationContext).client().newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    error("HTTP ${response.code} while downloading ${destination.name}")
                }
                val body = response.body ?: error("Empty response body")
                val total = body.contentLength()
                val input = body.byteStream()
                var downloaded = 0L
                var lastReported = 0L
                FileOutputStream(temp).use { output ->
                    input.use {
                        val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
                        while (true) {
                            val read = it.read(buffer)
                            if (read < 0) break
                            output.write(buffer, 0, read)
                            downloaded += read
                            if (downloaded - lastReported >= PROGRESS_INTERVAL_BYTES ||
                                (total > 0 && downloaded >= total)
                            ) {
                                lastReported = downloaded
                                onProgress(downloaded, total)
                            }
                        }
                    }
                }
            }
            if (expectedSha256 != null) {
                val actual = sha256(temp)
                if (!actual.equals(expectedSha256, ignoreCase = true)) {
                    error("Downloaded model checksum mismatch")
                }
            }
            if (!temp.renameTo(destination)) {
                temp.copyTo(destination, overwrite = true)
                temp.delete()
            }
        } finally {
            if (temp.exists()) temp.delete()
        }
    }

    private fun sha256(file: File): String {
        val digest = java.security.MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
            while (true) {
                val read = input.read(buffer)
                if (read < 0) break
                digest.update(buffer, 0, read)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    private fun progressNotification(title: String, text: String, percent: Int): ForegroundInfo {
        createDownloadChannel()
        val openIntent = android.app.PendingIntent.getActivity(
            applicationContext,
            0,
            Intent(applicationContext, OfflineModelsActivity::class.java),
            android.app.PendingIntent.FLAG_UPDATE_CURRENT or
                android.app.PendingIntent.FLAG_IMMUTABLE,
        )
        val notification = NotificationCompat.Builder(applicationContext, CHANNEL)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(title)
            .setContentText(text)
            .setProgress(100, percent, false)
            .setOngoing(true)
            .setContentIntent(openIntent)
            .build()
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ForegroundInfo(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC,
            )
        } else {
            ForegroundInfo(NOTIFICATION_ID, notification)
        }
    }

    private fun createDownloadChannel() {
        val manager = applicationContext.getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(
            NotificationChannel(
                CHANNEL,
                "Offline model downloads",
                NotificationManager.IMPORTANCE_LOW,
            ),
        )
    }

    companion object {
        private const val KEY_PACK_ID = "pack_id"
        const val KEY_PROGRESS = "progress"
        const val KEY_ERROR = "error"
        const val KEY_PHASE = "phase"
        const val KEY_SOURCE = "source"
        const val PHASE_PROBE = "probe"
        const val PHASE_SOURCE_SELECTED = "source_selected"
        const val PHASE_DOWNLOAD = "download"
        const val PHASE_FAILED = "failed"
        private const val CHANNEL = "offline_model_download"
        private const val NOTIFICATION_ID = 5101
        private const val PROGRESS_INTERVAL_BYTES = 4L * 1024 * 1024
        private const val PROBE_BYTES = 256 * 1024

        fun enqueue(context: Context, pack: OfflineModelPack): java.util.UUID {
            val wifiOnly = AppPreferences(context).wifiOnlyDownloads
            val request = OneTimeWorkRequestBuilder<ModelDownloadWorker>()
                .setInputData(workDataOf(KEY_PACK_ID to pack.id))
                .setConstraints(
                    Constraints.Builder()
                        .setRequiredNetworkType(
                            if (wifiOnly) NetworkType.UNMETERED else NetworkType.CONNECTED,
                        )
                        .build(),
                )
                .build()
            WorkManager.getInstance(context).enqueueUniqueWork(
                workName(pack.id),
                ExistingWorkPolicy.REPLACE,
                request,
            )
            return request.id
        }

        fun cancel(context: Context, packId: String) {
            WorkManager.getInstance(context).cancelUniqueWork(workName(packId))
        }

        fun workName(packId: String): String = "model_download_$packId"
    }
}

class ModelImportWorker(
    context: Context,
    params: WorkerParameters,
) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val packId = inputData.getString(KEY_PACK_ID) ?: return Result.failure()
        val uri = inputData.getString(KEY_URI)?.let(Uri::parse) ?: return Result.failure()
        val pack = OfflineModelCatalog.byId(packId) ?: return Result.failure()
        val repository = OfflineModelRepository(applicationContext)
        val destination = repository.modelDirectory(pack)
        val staging = File(destination.parentFile, "${pack.id}.importing")
        return try {
            withContext(Dispatchers.IO) {
                staging.deleteRecursively()
                destination.deleteRecursively()
                staging.mkdirs()
                unzip(uri, staging)
                val found = pack.requiredFiles.associateWith { name ->
                    staging.walkTopDown().firstOrNull { it.isFile && it.name == name }
                }
                if (found.values.any { it == null }) {
                    throw IllegalStateException("ZIP does not contain all required ONNX model files")
                }
                destination.mkdirs()
                found.forEach { (name, source) ->
                    source!!.copyTo(File(destination, name), overwrite = true)
                }
                staging.deleteRecursively()
            }
            Result.success()
        } catch (error: Exception) {
            staging.deleteRecursively()
            Result.failure(workDataOf(KEY_ERROR to (error.message ?: error.javaClass.simpleName)))
        }
    }

    private fun unzip(uri: Uri, target: File) {
        applicationContext.contentResolver.openInputStream(uri).use { raw ->
            requireNotNull(raw) { "Cannot open selected model archive" }
            ZipInputStream(raw.buffered()).use { zip ->
                while (true) {
                    val entry = zip.nextEntry ?: break
                    val safe = File(target, entry.name)
                    if (!safe.canonicalPath.startsWith(target.canonicalPath + File.separator)) {
                        throw SecurityException("Unsafe ZIP path")
                    }
                    if (entry.isDirectory) {
                        safe.mkdirs()
                    } else {
                        safe.parentFile?.mkdirs()
                        safe.outputStream().use { zip.copyTo(it) }
                    }
                    zip.closeEntry()
                }
            }
        }
    }

    companion object {
        private const val KEY_PACK_ID = "pack_id"
        private const val KEY_URI = "uri"
        const val KEY_ERROR = "error"

        fun enqueue(context: Context, packId: String, uri: Uri) {
            val request = OneTimeWorkRequestBuilder<ModelImportWorker>()
                .setInputData(
                    Data.Builder()
                        .putString(KEY_PACK_ID, packId)
                        .putString(KEY_URI, uri.toString())
                        .build(),
                )
                .build()
            WorkManager.getInstance(context).enqueueUniqueWork(
                workName(packId),
                ExistingWorkPolicy.REPLACE,
                request,
            )
        }

        fun workName(packId: String): String = "model_import_$packId"
    }
}
