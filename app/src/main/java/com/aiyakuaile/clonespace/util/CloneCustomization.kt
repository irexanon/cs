package com.aiyakuaile.clonespace.util

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.net.Uri
import android.util.Log
import java.io.File
import java.io.FileOutputStream

/**
 * Stores per-clone visual customizations (custom icon PNG + corner badge text & color)
 * and renders composed icons for the home grid, action sheet, and pinned desktop shortcuts.
 */
object CloneCustomization {

    private const val TAG = "CloneCustomization"
    private const val PREFS_NAME = "clone_customization"
    private const val ICON_DIR = "clone_icons"
    private const val ICON_SIZE = 192

    val BADGE_COLORS = intArrayOf(
        0xFF4F46E5.toInt(), // Indigo
        0xFFEF4444.toInt(), // Red
        0xFF10B981.toInt(), // Emerald
        0xFFF59E0B.toInt(), // Amber
        0xFF8B5CF6.toInt(), // Violet
        0xFF06B6D4.toInt(), // Cyan
        0xFFEC4899.toInt(), // Pink
        0xFF334155.toInt()  // Slate
    )

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private fun safePkg(packageName: String): String =
        packageName.replace(Regex("[^A-Za-z0-9._-]"), "_")

    private fun iconFile(context: Context, userId: Int, packageName: String): File {
        val dir = File(context.applicationContext.filesDir, ICON_DIR)
        if (!dir.exists()) dir.mkdirs()
        return File(dir, "${userId}_${safePkg(packageName)}.png")
    }

    private fun badgeTextKey(userId: Int, pkg: String) = "badge_text_${userId}_$pkg"
    private fun badgeColorKey(userId: Int, pkg: String) = "badge_color_${userId}_$pkg"

    fun hasCustomIcon(context: Context, userId: Int, packageName: String): Boolean =
        iconFile(context, userId, packageName).exists()

    fun getBadgeText(context: Context, userId: Int, packageName: String): String =
        prefs(context).getString(badgeTextKey(userId, packageName), "").orEmpty()

    fun getBadgeColor(context: Context, userId: Int, packageName: String): Int =
        prefs(context).getInt(badgeColorKey(userId, packageName), BADGE_COLORS[0])

    fun setBadge(context: Context, userId: Int, packageName: String, text: String?, color: Int) {
        val clean = text?.trim()?.take(4).orEmpty()
        prefs(context).edit().apply {
            if (clean.isEmpty()) {
                remove(badgeTextKey(userId, packageName))
            } else {
                putString(badgeTextKey(userId, packageName), clean)
            }
            putInt(badgeColorKey(userId, packageName), color)
            apply()
        }
    }

    fun saveCustomIcon(context: Context, userId: Int, packageName: String, uri: Uri): Boolean {
        return try {
            val raw = context.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream)
            } ?: return false
            val cropped = centerCropSquare(raw, ICON_SIZE)
            if (cropped !== raw) raw.recycle()
            val outFile = iconFile(context, userId, packageName)
            FileOutputStream(outFile).use { fos ->
                cropped.compress(Bitmap.CompressFormat.PNG, 95, fos)
            }
            cropped.recycle()
            true
        } catch (e: Exception) {
            Log.e(TAG, "Failed to save custom icon for $packageName", e)
            false
        }
    }

    fun clearCustomIcon(context: Context, userId: Int, packageName: String) {
        try {
            val file = iconFile(context, userId, packageName)
            if (file.exists()) file.delete()
        } catch (e: Exception) {
            Log.w(TAG, "Failed to delete custom icon", e)
        }
    }

    fun clear(context: Context, userId: Int, packageName: String) {
        clearCustomIcon(context, userId, packageName)
        prefs(context).edit().apply {
            remove(badgeTextKey(userId, packageName))
            remove(badgeColorKey(userId, packageName))
            apply()
        }
    }

    fun clearSpace(context: Context, userId: Int) {
        val dir = File(context.applicationContext.filesDir, ICON_DIR)
        val filePrefix = "${userId}_"
        dir.listFiles()?.forEach { file ->
            if (file.name.startsWith(filePrefix)) {
                file.delete()
            }
        }
        val p = prefs(context)
        val textPrefix = "badge_text_${userId}_"
        val colorPrefix = "badge_color_${userId}_"
        val editor = p.edit()
        p.all.keys.forEach { key ->
            if (key.startsWith(textPrefix) || key.startsWith(colorPrefix)) {
                editor.remove(key)
            }
        }
        editor.apply()
    }

    /**
     * Resolves the effective icon drawable for a clone: uses custom icon if set,
     * falls back to [originalIcon], and overlays the optional corner badge via Canvas.
     */
    fun resolveIcon(
        context: Context,
        userId: Int,
        packageName: String,
        originalIcon: Drawable?
    ): Drawable? {
        val customFile = iconFile(context, userId, packageName)
        val badgeText = getBadgeText(context, userId, packageName)
        val hasCustom = customFile.exists()
        if (!hasCustom && badgeText.isEmpty()) {
            return originalIcon
        }
        return try {
            val baseBitmap = if (hasCustom) {
                BitmapFactory.decodeFile(customFile.absolutePath)
            } else {
                drawableToBitmap(originalIcon, ICON_SIZE)
            } ?: return originalIcon

            val output = if (baseBitmap.width == ICON_SIZE && baseBitmap.height == ICON_SIZE && baseBitmap.isMutable) {
                baseBitmap
            } else {
                val bmp = Bitmap.createBitmap(ICON_SIZE, ICON_SIZE, Bitmap.Config.ARGB_8888)
                val canvas = Canvas(bmp)
                canvas.drawBitmap(
                    baseBitmap,
                    null,
                    Rect(0, 0, ICON_SIZE, ICON_SIZE),
                    Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
                )
                if (hasCustom) baseBitmap.recycle()
                bmp
            }

            if (badgeText.isNotEmpty()) {
                drawCornerBadge(output, badgeText, getBadgeColor(context, userId, packageName))
            }
            BitmapDrawable(context.resources, output)
        } catch (e: Exception) {
            Log.w(TAG, "Failed to compose custom icon for $packageName", e)
            originalIcon
        }
    }

    /**
     * Composes a live preview icon without mutating stored icon files or preferences.
     */
    fun previewIcon(
        context: Context,
        userId: Int,
        packageName: String,
        originalIcon: Drawable?,
        pendingImageUri: Uri?,
        resetCustomIcon: Boolean,
        badgeText: String?,
        badgeColor: Int
    ): Drawable? {
        return try {
            val baseBitmap: Bitmap? = when {
                pendingImageUri != null -> {
                    val raw = context.contentResolver.openInputStream(pendingImageUri)?.use { stream ->
                        BitmapFactory.decodeStream(stream)
                    }
                    if (raw != null) {
                        val cropped = centerCropSquare(raw, ICON_SIZE)
                        if (cropped !== raw) raw.recycle()
                        cropped
                    } else null
                }
                !resetCustomIcon && hasCustomIcon(context, userId, packageName) -> {
                    BitmapFactory.decodeFile(iconFile(context, userId, packageName).absolutePath)
                }
                else -> drawableToBitmap(originalIcon, ICON_SIZE)
            }
            if (baseBitmap == null) return originalIcon

            val output = Bitmap.createBitmap(ICON_SIZE, ICON_SIZE, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(output)
            canvas.drawBitmap(
                baseBitmap,
                null,
                Rect(0, 0, ICON_SIZE, ICON_SIZE),
                Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
            )
            baseBitmap.recycle()

            val cleanBadge = badgeText?.trim()?.take(4).orEmpty()
            if (cleanBadge.isNotEmpty()) {
                drawCornerBadge(output, cleanBadge, badgeColor)
            }
            BitmapDrawable(context.resources, output)
        } catch (e: Exception) {
            Log.w(TAG, "Failed to preview custom icon for $packageName", e)
            originalIcon
        }
    }

    private fun drawableToBitmap(drawable: Drawable?, size: Int): Bitmap? {
        if (drawable == null) return null
        val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        drawable.setBounds(0, 0, size, size)
        drawable.draw(canvas)
        return bitmap
    }

    private fun centerCropSquare(source: Bitmap, targetSize: Int): Bitmap {
        val minDim = minOf(source.width, source.height)
        val x = (source.width - minDim) / 2
        val y = (source.height - minDim) / 2
        val out = Bitmap.createBitmap(targetSize, targetSize, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        val srcRect = Rect(x, y, x + minDim, y + minDim)
        val dstRect = Rect(0, 0, targetSize, targetSize)
        canvas.drawBitmap(
            source,
            srcRect,
            dstRect,
            Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        )
        return out
    }

    private fun drawCornerBadge(bitmap: Bitmap, text: String, badgeColor: Int) {
        val canvas = Canvas(bitmap)
        val w = bitmap.width.toFloat()
        val h = bitmap.height.toFloat()

        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textSize = if (text.length <= 2) w * 0.24f else w * 0.19f
            textAlign = Paint.Align.CENTER
        }
        val textWidth = textPaint.measureText(text)
        val padH = w * 0.08f
        val pillH = h * 0.34f
        val pillW = maxOf(pillH, textWidth + padH * 2f).coerceAtMost(w * 0.72f)
        val margin = w * 0.04f

        val rect = RectF(w - pillW - margin, h - pillH - margin, w - margin, h - margin)
        val radius = pillH / 2f

        val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            style = Paint.Style.FILL
        }
        val border = w * 0.025f
        val outerRect = RectF(
            rect.left - border,
            rect.top - border,
            rect.right + border,
            rect.bottom + border
        )
        canvas.drawRoundRect(outerRect, radius + border, radius + border, borderPaint)

        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = badgeColor
            style = Paint.Style.FILL
        }
        canvas.drawRoundRect(rect, radius, radius, bgPaint)

        val fm = textPaint.fontMetrics
        val textY = rect.centerY() - (fm.ascent + fm.descent) / 2f
        canvas.drawText(text, rect.centerX(), textY, textPaint)
    }
}
