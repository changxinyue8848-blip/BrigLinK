package com.bubblelens.app.capture

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.graphics.PixelFormat
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.ImageReader
import android.media.projection.MediaProjection
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.view.WindowManager

@SuppressLint("WrongConstant")
class ScreenCaptureSession(
    private val context: Context,
    private val projection: MediaProjection,
    private val onProjectionStopped: () -> Unit,
) {
    private val mainHandler = Handler(Looper.getMainLooper())
    private var imageReader: ImageReader? = null
    private var virtualDisplay: VirtualDisplay? = null
    private var released = false

    private val projectionCallback = object : MediaProjection.Callback() {
        override fun onStop() {
            if (!released) onProjectionStopped()
        }
    }

    val isActive: Boolean get() = !released && virtualDisplay != null

    fun start(): Boolean {
        if (released || virtualDisplay != null) return false

        val metrics = screenMetrics(context)
        if (metrics.width <= 0 || metrics.height <= 0) return false

        projection.registerCallback(projectionCallback, mainHandler)
        val reader = ImageReader.newInstance(
            metrics.width,
            metrics.height,
            PixelFormat.RGBA_8888,
            2,
        )
        imageReader = reader

        // Android 14+ permits one virtual display per consent session. Keep this display
        // alive and sample its latest Image for every subsequent floating-button click.
        virtualDisplay = projection.createVirtualDisplay(
            "BubbleLensCapture",
            metrics.width,
            metrics.height,
            metrics.densityDpi,
            DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
            reader.surface,
            null,
            mainHandler,
        )
        return virtualDisplay != null
    }

    fun captureLatestBitmap(): Bitmap? {
        if (!isActive) return null
        val image = imageReader?.acquireLatestImage() ?: return null
        var paddedBitmap: Bitmap? = null
        try {
            val plane = image.planes.firstOrNull() ?: return null
            val buffer = plane.buffer
            buffer.rewind()
            val pixelStride = plane.pixelStride.coerceAtLeast(1)
            val rowStride = plane.rowStride
            val paddedWidth = rowStride / pixelStride
            if (image.width <= 0 || image.height <= 0 || paddedWidth < image.width) return null

            paddedBitmap = Bitmap.createBitmap(paddedWidth, image.height, Bitmap.Config.ARGB_8888)
            paddedBitmap.copyPixelsFromBuffer(buffer)
            if (paddedWidth == image.width) {
                return paddedBitmap.also { paddedBitmap = null }
            }
            return Bitmap.createBitmap(paddedBitmap, 0, 0, image.width, image.height)
        } finally {
            paddedBitmap?.recycle()
            image.close()
        }
    }

    fun release() {
        if (released) return
        released = true
        virtualDisplay?.release()
        virtualDisplay = null
        imageReader?.close()
        imageReader = null
        runCatching { projection.unregisterCallback(projectionCallback) }
        runCatching { projection.stop() }
    }

    private data class ScreenMetrics(
        val width: Int,
        val height: Int,
        val densityDpi: Int,
    )

    private fun screenMetrics(context: Context): ScreenMetrics {
        val windowManager = context.getSystemService(WindowManager::class.java)
        val bounds = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            windowManager.maximumWindowMetrics.bounds
        } else {
            @Suppress("DEPRECATION")
            android.graphics.Rect(
                0,
                0,
                context.resources.displayMetrics.widthPixels,
                context.resources.displayMetrics.heightPixels,
            )
        }
        return ScreenMetrics(
            width = bounds.width(),
            height = bounds.height(),
            densityDpi = context.resources.displayMetrics.densityDpi,
        )
    }
}
