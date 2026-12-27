package com.onebitmonochrome.blacksbbox.util

import android.content.Context
import android.content.Intent
import android.content.pm.ShortcutInfo
import android.content.pm.ShortcutManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import android.graphics.drawable.Icon
import android.os.Build
import android.util.Log
import androidx.core.graphics.drawable.toBitmap
import com.onebitmonochrome.blacksbbox.data.CloneStore
import com.onebitmonochrome.blacksbbox.view.main.ShortcutActivity

/**
 * Ported from AppTwin's GroupAppShortcutPublisher.
 * Reconciles pinned launcher shortcuts when clones are renamed, moved, or removed.
 */
object ShortcutReconciler {

    private const val TAG = "ShortcutReconciler"

    fun reconcile(context: Context): Int {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.N_MR1) return 0
        val sm = context.getSystemService(ShortcutManager::class.java) ?: return 0
        val pinned = runCatching { sm.pinnedShortcuts }.getOrDefault(emptyList())
        if (pinned.isEmpty()) return 0

        val cloneMap = HashMap<String, Pair<CloneStore.Group, CloneStore.Clone>>()
        for (group in CloneStore.groups()) {
            for (clone in CloneStore.groupClones(group.id)) {
                cloneMap[clone.packageName + clone.userId] = group to clone
            }
        }

        val pm = context.packageManager
        val updates = ArrayList<ShortcutInfo>()
        for (shortcut in pinned) {
            val match = cloneMap[shortcut.id]
            if (match == null) {
                if (shortcut.isEnabled) {
                    runCatching {
                        sm.disableShortcuts(listOf(shortcut.id), "Clone removed from SwiftSpace")
                    }
                }
                continue
            }
            val (group, clone) = match
            val label = buildString {
                append(clone.label?.takeIf { it.isNotBlank() }
                    ?: runCatching { pm.getApplicationLabel(pm.getApplicationInfo(clone.packageName, 0)).toString() }
                        .getOrDefault(clone.packageName))
                append(" · ")
                append(group.name)
            }
            val intent = Intent(context, ShortcutActivity::class.java)
                .setAction(Intent.ACTION_MAIN)
                .putExtra("pkg", clone.packageName)
                .putExtra("userId", clone.userId)

            val iconDrawable = runCatching { pm.getApplicationIcon(clone.packageName) }.getOrNull()
            val builder = ShortcutInfo.Builder(context, shortcut.id)
                .setShortLabel(label.take(24))
                .setLongLabel(label)
                .setIntent(intent)
            if (iconDrawable != null) {
                builder.setIcon(Icon.createWithBitmap(iconDrawable.toBitmap(128, 128)))
            }
            updates += builder.build()
        }

        if (updates.isNotEmpty()) {
            runCatching { sm.updateShortcuts(updates) }
                .onFailure { Log.w(TAG, "updateShortcuts failed: ${it.message}") }
        }
        return updates.size
    }

    fun toGreyscale(source: Bitmap): Bitmap {
        val out = Bitmap.createBitmap(source.width, source.height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        val cm = ColorMatrix().apply { setSaturation(0f) }
        paint.colorFilter = ColorMatrixColorFilter(cm)
        canvas.drawBitmap(source, 0f, 0f, paint)
        return out
    }
}
