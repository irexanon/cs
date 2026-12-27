package com.onebitmonochrome.blacksbbox.autotest

import android.content.Context
import android.graphics.Bitmap
import android.graphics.PixelFormat
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.ImageReader
import android.media.projection.MediaProjection
import android.os.Handler
import android.os.HandlerThread
import android.os.Looper
import android.util.DisplayMetrics
import android.util.Log
import android.view.WindowManager
import java.io.File
import java.io.FileOutputStream
import kotlin.math.min

/**
 * Android 14/15-safe MediaProjection screenshot capturer + blank/black-screen detector.
 * Registers the mandatory MediaProjection.Callback before creating a VirtualDisplay.
 */
class AutoTestScreenCapturer(
    context: Context,
    private val projection: MediaProjection
) {
    private val TAG = "AutoTestScreenCapturer"
    private val appContext = context.applicationContext
    private val captureThread = HandlerThread("AutoTestCapture").apply { start() }
    private val captureHandler = Handler(captureThread.looper)
    private val mainHandler = Handler(Looper.getMainLooper())

    @Volatile
    private var active = true
    private var imageReader: ImageReader? = null
    private var virtualDisplay: VirtualDisplay? = null
    private var width = 0
    private var height = 0

    private val callback = object : MediaProjection.Callback() {
        override fun onStop() {
            active = false
            Log.i(TAG, "MediaProjection stopped by system")
            releaseDisplayOnly()
        }
    }

    init {
        val metrics = DisplayMetrics()
        val wm = appContext.getSystemService(Context.WINDOW_SERVICE) as WindowManager
        @Suppress("DEPRECATION")
        wm.defaultDisplay?.getRealMetrics(metrics)
        // Downscale to max 540px wide so screenshots are fast, crisp, and small in ZIP bundles.
        val rawW = if (metrics.widthPixels > 0) metrics.widthPixels else 1080
        val rawH = if (metrics.heightPixels > 0) metrics.heightPixels else 2400
        val scale = min(1.0f, 540f / rawW.toFloat())
        width = ((rawW * scale).toInt().coerceAtLeast(240) / 2) * 2
        height = ((rawH * scale).toInt().coerceAtLeast(320) / 2) * 2
        val densityDpi = metrics.densityDpi.coerceAtLeast(160)

        try {
            projection.registerCallback(callback, mainHandler)
            val reader = ImageReader.newInstance(width, height, PixelFormat.RGBA_8888, 2)
            imageReader = reader
            virtualDisplay = projection.createVirtualDisplay(
                "SwiftSpaceAutoTest",
                width,
                height,
                densityDpi,
                DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
                reader.surface,
                null,
                captureHandler
            )
            // Warm up one frame briefly.
            Thread.sleep(250)
        } catch (t: Throwable) {
            active = false
            Log.e(TAG, "Failed to start VirtualDisplay: ${t.message}", t)
            close()
        }
    }

    fun isReady(): Boolean = active && imageReader != null && virtualDisplay != null

    fun captureJpeg(outFile: File): ScreenAnalysis {
        if (!isReady()) return ScreenAnalysis(captured = false, verdict = "PROJECTION_INACTIVE")
        val reader = imageReader ?: return ScreenAnalysis(captured = false, verdict = "NO_READER")

        // Drain stale frame and grab freshest available frame.
        var image = runCatching { reader.acquireLatestImage() }.getOrNull()
        if (image == null) {
            for (i in 0 until 8) {
                Thread.sleep(120)
                image = runCatching { reader.acquireLatestImage() }.getOrNull()
                if (image != null) break
            }
        }
        if (image == null) {
            return ScreenAnalysis(captured = false, verdict = "NO_FRAME_AVAILABLE")
        }

        return try {
            val plane = image.planes[0]
            val buffer = plane.buffer
            val pixelStride = plane.pixelStride
            val rowStride = plane.rowStride
            val rowPadding = rowStride - pixelStride * width
            val paddedWidth = width + rowPadding / pixelStride
            val rawBitmap = Bitmap.createBitmap(paddedWidth, height, Bitmap.Config.ARGB_8888)
            rawBitmap.copyPixelsFromBuffer(buffer)
            val cropped = if (paddedWidth != width) {
                Bitmap.createBitmap(rawBitmap, 0, 0, width, height).also { rawBitmap.recycle() }
            } else {
                rawBitmap
            }

            val analysis = analyzeBitmap(cropped)
            outFile.parentFile?.mkdirs()
            FileOutputStream(outFile).use { fos ->
                cropped.compress(Bitmap.CompressFormat.JPEG, 78, fos)
            }
            cropped.recycle()
            analysis.copy(captured = true, file = outFile, width = width, height = height)
        } catch (t: Throwable) {
            Log.e(TAG, "Screenshot capture failed: ${t.message}", t)
            ScreenAnalysis(captured = false, verdict = "CAPTURE_ERROR: ${t.message?.take(60)}")
        } finally {
            runCatching { image.close() }
        }
    }

    /**
     * Samples an evenly spaced 24x24 grid in the middle 80% of the screen
     * (ignoring status bar & nav bar) to detect stuck black/white/blank screens.
     */
    private fun analyzeBitmap(bmp: Bitmap): ScreenAnalysis {
        val w = bmp.width
        val h = bmp.height
        val xStart = (w * 0.10f).toInt()
        val xEnd = (w * 0.90f).toInt()
        val yStart = (h * 0.12f).toInt()
        val yEnd = (h * 0.88f).toInt()
        val steps = 24
        val stepX = ((xEnd - xStart) / steps).coerceAtLeast(1)
        val stepY = ((yEnd - yStart) / steps).coerceAtLeast(1)

        var sum = 0.0
        var sumSq = 0.0
        var count = 0
        var nearBlack = 0
        var nearWhite = 0

        var y = yStart
        while (y < yEnd) {
            var x = xStart
            while (x < xEnd) {
                val px = bmp.getPixel(x, y)
                val r = (px shr 16) and 0xFF
                val g = (px shr 8) and 0xFF
                val b = px and 0xFF
                val luma = 0.299 * r + 0.587 * g + 0.114 * b
                sum += luma
                sumSq += luma * luma
                if (luma < 14.0) nearBlack++
                if (luma > 242.0) nearWhite++
                count++
                x += stepX
            }
            y += stepY
        }

        if (count == 0) return ScreenAnalysis(captured = true, verdict = "EMPTY_SAMPLE")
        val mean = sum / count
        val variance = (sumSq / count) - (mean * mean)
        val blackRatio = nearBlack.toDouble() / count
        val whiteRatio = nearWhite.toDouble() / count

        val verdict = when {
            blackRatio > 0.96 -> "BLANK_BLACK_SCREEN"
            whiteRatio > 0.96 -> "BLANK_WHITE_SCREEN"
            variance < 6.0 -> "UNIFORM_STUCK_SCREEN"
            else -> "UI_RENDERED"
        }
        return ScreenAnalysis(
            captured = true,
            verdict = verdict,
            avgLuma = mean.toInt(),
            variance = variance
        )
    }

    private fun releaseDisplayOnly() {
        runCatching { virtualDisplay?.release() }
        virtualDisplay = null
        runCatching { imageReader?.close() }
        imageReader = null
    }

    fun close() {
        active = false
        releaseDisplayOnly()
        runCatching { projection.unregisterCallback(callback) }
        runCatching { projection.stop() }
        runCatching { captureThread.quitSafely() }
    }
}
