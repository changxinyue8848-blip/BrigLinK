package com.bubblelens.app

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.IBinder
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.bubblelens.app.capture.CaptureServiceState
import com.bubblelens.app.capture.ScreenCaptureSession
import com.bubblelens.app.floating.FloatingUi
import com.bubblelens.api.dlc.HookEvent
import com.bubblelens.api.dlc.HookPoint
import com.bubblelens.api.model.ApiOcrLine
import com.bubblelens.app.dlc.DlcHost
import com.bubblelens.app.model.OcrLine
import com.bubblelens.app.model.TranslatedBubble
import com.bubblelens.app.ocr.OcrEngine
import com.bubblelens.app.ocr.OcrScript
import com.bubblelens.app.extension.EngineIds
import com.bubblelens.app.settings.AppPreferences
import com.bubblelens.app.storage.StorageUsage
import com.bubblelens.app.text.ChatTextSegmenter
import com.bubblelens.app.translate.TranslationEngine
import com.bubblelens.app.translate.TranslationLanguages
import com.bubblelens.app.translate.TranslatorFactory
import com.bubblelens.app.translate.offline.OfflineBackend
import com.bubblelens.app.translate.offline.OfflineModelCatalog
import com.bubblelens.app.translate.offline.OfflineModelRepository
import com.bubblelens.app.translate.offline.OnnxTranslatorCache
import com.google.mlkit.nl.translate.TranslateLanguage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.concurrent.atomic.AtomicBoolean

class CaptureService : Service() {
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val processing = AtomicBoolean(false)
    private var processingJob: Job? = null
    private var captureSession: ScreenCaptureSession? = null
    private var floatingUi: FloatingUi? = null
    private val ocrEngine = OcrEngine()

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                stopSession()
                stopSelf()
                return START_NOT_STICKY
            }

            ACTION_START -> startProjectionSession(intent)
        }
        return START_NOT_STICKY
    }

    private fun startProjectionSession(intent: Intent) {
        if (captureSession?.isActive == true) return

        startAsForeground()

        val resultCode = intent.getIntExtra(EXTRA_RESULT_CODE, 0)
        val resultData = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            intent.getParcelableExtra(EXTRA_RESULT_DATA, Intent::class.java)
        } else {
            @Suppress("DEPRECATION")
            intent.getParcelableExtra(EXTRA_RESULT_DATA)
        }
        if (resultCode == 0 || resultData == null) {
            stopSelf()
            return
        }

        val projectionManager = getSystemService(MediaProjectionManager::class.java)
        val projection: MediaProjection = try {
            projectionManager.getMediaProjection(resultCode, resultData)
                ?: throw IllegalStateException("MediaProjection unavailable")
        } catch (_: Exception) {
            stopSelf()
            return
        }

        val session = ScreenCaptureSession(
            context = this,
            projection = projection,
            onProjectionStopped = {
                stopSession()
                stopSelf()
            },
        )
        if (!session.start()) {
            session.release()
            stopSelf()
            return
        }
        captureSession = session

        val ui = FloatingUi(this) { captureAndTranslate() }
        floatingUi = ui
        ui.showBubble()
        CaptureServiceState.setRunning(true)
    }

    private fun captureAndTranslate() {
        if (!processing.compareAndSet(false, true)) {
            floatingUi?.showLoading()
            floatingUi?.updateStatus(getString(R.string.status_still_processing))
            return
        }
        val session = captureSession
        val ui = floatingUi
        if (session?.isActive != true || ui == null) {
            processing.set(false)
            ui?.showError(getString(R.string.service_not_ready))
            return
        }

        processingJob = serviceScope.launch {
            ui.showLoading()
            updateNotification(getString(R.string.notification_processing))
            var bitmap: android.graphics.Bitmap? = null
            try {
                bitmap = withContext(Dispatchers.Default) {
                    session.captureLatestBitmap()
                } ?: throw IllegalStateException(getString(R.string.capture_failed))
                Log.d(PIPELINE_TAG, "capture_ready")

                val preferences = AppPreferences(this@CaptureService)
                val sourceCode = preferences.sourceLanguage
                val targetCode = preferences.targetLanguage
                val sourceOption = TranslationLanguages.byCode(sourceCode)
                    ?: TranslationLanguages.sourceOptions.first()
                val targetOption = TranslationLanguages.byCode(targetCode)
                    ?: TranslationLanguages.targetOptions.first()
                val script = ocrScriptFor(sourceCode)

                val rawOcr = withContext(Dispatchers.Default) {
                    ocrEngine.recognize(bitmap, script)
                }
                Log.d(PIPELINE_TAG, "ocr_lines=${rawOcr.lines.size}")
                if (rawOcr.lines.isEmpty()) {
                    ui.showError(getString(R.string.overlay_empty))
                    return@launch
                }

                // DLC 可以在分段前修正 OCR 文本（去水印、去广告、纠正识别错误）。
                val hookedOcr = DlcHost.dispatch(
                    HookEvent(
                        point = HookPoint.OCR_RAW,
                        lines = rawOcr.lines.map {
                            ApiOcrLine(it.text, it.left, it.top, it.right, it.bottom, it.confidence)
                        },
                        sourceLanguage = sourceCode,
                        targetLanguage = targetCode,
                    ),
                )
                val ocrLines = if (hookedOcr.lines.isEmpty()) {
                    rawOcr.lines
                } else {
                    hookedOcr.lines.map {
                        OcrLine(it.text, it.left, it.top, it.right, it.bottom, it.confidence)
                    }
                }

                val grouped = ChatTextSegmenter.segment(ocrLines, bitmap.width)
                Log.d(PIPELINE_TAG, "message_groups=${grouped.size}")
                if (grouped.isEmpty()) {
                    ui.showError(getString(R.string.overlay_empty))
                    return@launch
                }

                ui.updateStatus(getString(R.string.status_model_preparing))
                val translation = translateBubbles(grouped, sourceCode, targetCode, ui)
                Log.d(PIPELINE_TAG, "translation_ready")
                ui.showResult(
                    bubbles = translation.bubbles,
                    recognizerName = getString(rawOcr.script.labelRes),
                    sourceLabel = sourceOption.label(this@CaptureService),
                    targetLabel = targetOption.label(this@CaptureService),
                    engineLabel = if (sourceCode == targetCode) {
                        getString(R.string.engine_original)
                    } else {
                        translation.engineLabel
                    },
                )
                updateNotification(getString(R.string.notification_result, translation.bubbles.size))
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                Log.e(PIPELINE_TAG, "pipeline_failed=${error.javaClass.simpleName}")
                val message = error.message?.takeIf { it.isNotBlank() }
                ui.showError(
                    getString(
                        R.string.translation_failed,
                        message ?: getString(R.string.unknown_error),
                    ),
                )
                updateNotification(getString(R.string.notification_error))
            } finally {
                bitmap?.recycle()
                processing.set(false)
            }
        }
    }

    private data class TranslationOutcome(
        val bubbles: List<TranslatedBubble>,
        val engineLabel: String,
    )

    private suspend fun translateBubbles(
        grouped: List<com.bubblelens.app.model.BubbleGroup>,
        sourceCode: String,
        targetCode: String,
        ui: FloatingUi,
    ): TranslationOutcome {
        if (sourceCode == targetCode) {
            return TranslationOutcome(
                bubbles = grouped.map { bubble ->
                    TranslatedBubble(
                        index = bubble.index,
                        sourceText = bubble.sourceText,
                        paragraphs = bubble.paragraphs.map { paragraph ->
                            paragraph.map {
                                com.bubblelens.app.model.TranslatedSentence(
                                    source = it,
                                    translation = it,
                                )
                            }
                        },
                    )
                },
                engineLabel = getString(R.string.engine_original),
            )
        }

        val preferences = AppPreferences(this)
        if (preferences.engineId == EngineIds.LOCAL) {
            val repository = OfflineModelRepository(this)
            val activeId = preferences.offlineModelId
            val pack = if (activeId == OfflineModelCatalog.AUTO_ID) {
                repository.resolveForLanguagePair(sourceCode, targetCode)
            } else {
                OfflineModelCatalog.byId(activeId)
            }
            if (activeId != OfflineModelCatalog.ML_KIT_ID && pack != null &&
                !repository.isInstalled(pack)
            ) {
                error(getString(R.string.model_required_but_missing))
            }
            if (pack != null && pack.backend == OfflineBackend.OPUS_MT &&
                (pack.sourceCode != sourceCode || pack.targetCode != targetCode)
            ) {
                error(
                    getString(
                        R.string.model_language_mismatch,
                        TranslationLanguages.sourceName(this, sourceCode),
                        TranslationLanguages.sourceName(this, targetCode),
                    ),
                )
            }
        }

        TranslatorFactory.create(this, sourceCode, targetCode).use { translator ->
            val trackLocalModel =
                AppPreferences(this@CaptureService).engineId == EngineIds.LOCAL
            val storageBefore = if (trackLocalModel) {
                StorageUsage.appDataBytes(this@CaptureService)
            } else {
                0L
            }
            translator.prepare()
            if (trackLocalModel) {
                val storageAfter = StorageUsage.appDataBytes(this@CaptureService)
                val growth = (storageAfter - storageBefore).coerceAtLeast(0)
                if (growth > 0) {
                    val preferences = AppPreferences(this@CaptureService)
                    preferences.setMeasuredPackBytes(targetCode, growth)
                }
            }
            ui.updateStatus(getString(R.string.status_translating))
            val paragraphTexts = DlcHost.dispatchTexts(
                HookPoint.TRANSLATION_BEFORE,
                grouped.flatMap { bubble ->
                    bubble.paragraphs.map { it.joinToString("\n") }
                },
            )
            val rawParagraphs = translator.translateAll(paragraphTexts)
            // DLC 可对译文做后处理（术语统一、敏感词高亮前的替换等）。
            val translatedParagraphs = DlcHost.dispatchTexts(
                HookPoint.TRANSLATION_AFTER,
                rawParagraphs,
            )
            if (translatedParagraphs.size != paragraphTexts.size) {
                error(
                    "Translator returned ${translatedParagraphs.size} results " +
                        "for ${paragraphTexts.size} paragraphs",
                )
            }
            var paragraphIndex = 0
            val bubbles = grouped.map { bubble ->
                TranslatedBubble(
                    index = bubble.index,
                    sourceText = bubble.sourceText,
                    paragraphs = bubble.paragraphs.map { paragraph ->
                        val sourceParagraph = paragraph.joinToString("\n")
                        val translated = translatedParagraphs[paragraphIndex++]
                        val translatedLines = com.bubblelens.app.text.SentenceSplitter
                            .split(translated)
                            .ifEmpty { listOf(translated) }
                        translatedLines.mapIndexed { index, line ->
                            com.bubblelens.app.model.TranslatedSentence(
                                source = paragraph.getOrElse(index) { sourceParagraph },
                                translation = line,
                                startsParagraph = index == 0,
                            )
                        }
                    },
                )
            }
            return TranslationOutcome(bubbles = bubbles, engineLabel = translator.engineLabel)
        }
    }

    private fun ocrScriptFor(languageCode: String): OcrScript = when (languageCode) {
        TranslateLanguage.CHINESE -> OcrScript.CHINESE
        TranslateLanguage.JAPANESE -> OcrScript.JAPANESE
        TranslateLanguage.KOREAN -> OcrScript.KOREAN
        TranslateLanguage.HINDI -> OcrScript.DEVANAGARI
        else -> OcrScript.LATIN
    }

    private fun startAsForeground() {
        val notification = buildNotification(getString(R.string.notification_body))
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION,
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    private fun updateNotification(message: String) {
        val manager = getSystemService(NotificationManager::class.java)
        manager.notify(NOTIFICATION_ID, buildNotification(message))
    }

    private fun buildNotification(body: String): Notification {
        val openIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val stopIntent = PendingIntent.getService(
            this,
            1,
            Intent(this, CaptureService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        return NotificationCompat.Builder(this, NOTIFICATION_CHANNEL)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(getString(R.string.notification_title))
            .setContentText(body)
            .setContentIntent(openIntent)
            .setOngoing(true)
            .setSilent(true)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .addAction(0, getString(R.string.notification_stop), stopIntent)
            .build()
    }

    private fun createNotificationChannel() {
        val manager = getSystemService(NotificationManager::class.java)
        val channel = NotificationChannel(
            NOTIFICATION_CHANNEL,
            getString(R.string.notification_channel),
            NotificationManager.IMPORTANCE_LOW,
        ).apply {
            description = getString(R.string.privacy_notice)
            setShowBadge(false)
        }
        manager.createNotificationChannel(channel)
    }

    private fun stopSession() {
        processingJob?.cancel()
        processingJob = null
        processing.set(false)
        floatingUi?.dispose()
        floatingUi = null
        captureSession?.release()
        captureSession = null
        CaptureServiceState.setRunning(false)
        stopForeground(STOP_FOREGROUND_REMOVE)
    }

    override fun onDestroy() {
        stopSession()
        OnnxTranslatorCache.clear()
        serviceScope.cancel()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        private const val ACTION_START = "com.bubblelens.app.action.START"
        private const val ACTION_STOP = "com.bubblelens.app.action.STOP"
        private const val EXTRA_RESULT_CODE = "result_code"
        private const val EXTRA_RESULT_DATA = "result_data"
        private const val NOTIFICATION_CHANNEL = "capture_translate"
        private const val NOTIFICATION_ID = 4102
        private const val PIPELINE_TAG = "BubbleLensPipeline"

        fun start(context: Context, resultCode: Int, resultData: Intent) {
            val intent = Intent(context, CaptureService::class.java).apply {
                action = ACTION_START
                putExtra(EXTRA_RESULT_CODE, resultCode)
                putExtra(EXTRA_RESULT_DATA, resultData)
            }
            ContextCompat.startForegroundService(context, intent)
        }

        fun stop(context: Context) {
            context.startService(
                Intent(context, CaptureService::class.java).setAction(ACTION_STOP),
            )
        }
    }
}
