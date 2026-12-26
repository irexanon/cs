package com.onebitmonochrome.blacksbbox.util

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
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream

/**
 * Per-clone custom icon and corner badge overlay (ported from SiloSpace + Clone App Pro).
 * Stored inside app-private filesDir and SharedPreferences — zero storage permissions needed.
 */
object CloneCustomization {

    private const val TAG = "CloneCustomization"
    private const val PREFS = "swiftspace_clone_custom"
    private const val ICON_DIR = "clone_icons"
    private const val ICON_SIZE = 192

    val BADGE_COLORS = intArrayOf(
        Color.parseColor("#575EE2"), // Indigo
        Color.parseColor("#FF7A59"), // Coral
        Color.parseColor("#24B5A3"), // Mint
        Color.parseColor("#E11D48"), // Rose
        Color.parseColor("#D97706"), // Amber
        Color.parseColor("#7C3AED"), // Violet
        Color.parseColor("#0284C7"), // Sky
        Color.parseColor("#1E293B")  // Slate
    )

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    private fun badgeTextKey(userId: Int, packageName: String) = "badge_text_${userId}_$packageName"
    private fun badgeColorKey(userId: Int, packageName: String) = "badge_color_${userId}_$packageName"

    private fun iconFile(context: Context, userId: Int, packageName: String): File {
        val dir = File(context.applicationContext.filesDir, ICON_DIR)
        if (!dir.exists()) dir.mkdirs()
        val safePkg = packageName.replace(Regex("[^a-zA-Z0-9._-]"), "_")
        return File(dir, "${userId}_${safePkg}.png")
    }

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
                putInt(badgeColorKey(userId, packageName), color)
            }
            apply()
        }
    }

    fun hasCustomIcon(context: Context, userId: Int, packageName: String): Boolean =
        iconFile(context, userId, packageName).exists()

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

            val output = Bitmap.createBitmap(ICON_SIZE, ICON_SIZE, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(output)
            canvas.drawBitmap(
                baseBitmap,
                null,
                Rect(0, 0, ICON_SIZE, ICON_SIZE),
                Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
            )
            if (hasCustom) baseBitmap.recycle()

            if (badgeText.isNotEmpty()) {
                drawCornerBadge(output, badgeText, getBadgeColor(context, userId, packageName))
            }
            BitmapDrawable(context.resources, output)
        } catch (e: Exception) {
            Log.w(TAG, "Failed to compose custom icon for $packageName", e)
            originalIcon
        }
    }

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

    fun exportBadgesJson(context: Context): JSONObject {
        val out = JSONObject()
        val all = prefs(context).all
        for ((k, v) in all) {
            if (k.startsWith("badge_text_") && v is String && v.isNotEmpty()) {
                val suffix = k.removePrefix("badge_text_")
                val color = (all["badge_color_$suffix"] as? Int) ?: BADGE_COLORS[0]
                out.put(suffix, JSONObject().put("text", v).put("color", color))
            }
        }
        return out
    }

    fun importBadgesJson(context: Context, json: JSONObject): Int {
        val editor = prefs(context).edit()
        var count = 0
        val keys = json.keys()
        while (keys.hasNext()) {
            val suffix = keys.next()
            val obj = json.optJSONObject(suffix) ?: continue
            val text = obj.optString("text").trim().take(4)
            if (text.isNotEmpty()) {
                editor.putString("badge_text_$suffix", text)
                editor.putInt("badge_color_$suffix", obj.optInt("color", BADGE_COLORS[0]))
                count++
            }
        }
        editor.apply()
        return count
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
