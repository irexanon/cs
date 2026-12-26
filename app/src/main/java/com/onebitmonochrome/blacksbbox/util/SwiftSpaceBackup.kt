package com.onebitmonochrome.blacksbbox.util

import android.content.Context
import android.net.Uri
import com.onebitmonochrome.blacksbbox.data.CloneStore
import org.json.JSONObject
import java.nio.charset.StandardCharsets

/**
 * Zero-permission SAF Local JSON Backup & Restore (KongyeSpace-inspired).
 * Exports/imports Location Favorites, Clone Badge Customizations,
 * Location Motion & Place Labels, and Clone Custom Display Names.
 */
object SwiftSpaceBackup {

    private const val FORMAT_VERSION = 1

    data class RestoreSummary(
        val favoritesAdded: Int,
        val badgesRestored: Int,
        val labelsRestored: Int
    )

    fun exportToUri(context: Context, uri: Uri): Boolean {
        return try {
            val root = JSONObject().apply {
                put("formatVersion", FORMAT_VERSION)
                put("app", "SwiftSpace")
                put("exportedAt", System.currentTimeMillis())
                put("locationFavorites", LocationFavoritesStore.toJsonArray(context))
                put("locationMotion", LocationMotionPrefs.exportJson(context))
                put("cloneBadges", CloneCustomization.exportBadgesJson(context))
                val labels = JSONObject()
                CloneStore.groups().flatMap { CloneStore.groupClones(it.id) }.forEach { clone ->
                    if (!clone.label.isNullOrBlank()) {
                        labels.put(clone.key, clone.label)
                    }
                }
                put("cloneLabels", labels)
            }
            context.contentResolver.openOutputStream(uri)?.use { out ->
                out.write(root.toString(2).toByteArray(StandardCharsets.UTF_8))
            } ?: return false
            true
        } catch (_: Exception) {
            false
        }
    }

    fun importFromUri(context: Context, uri: Uri): RestoreSummary? {
        return try {
            val raw = context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
                ?: return null
            val root = JSONObject(raw)

            val favAdded = root.optJSONArray("locationFavorites")?.let {
                LocationFavoritesStore.mergeFromJsonArray(context, it)
            } ?: 0

            root.optJSONObject("locationMotion")?.let {
                LocationMotionPrefs.importJson(it, context)
            }

            val badgesRestored = root.optJSONObject("cloneBadges")?.let {
                CloneCustomization.importBadgesJson(context, it)
            } ?: 0

            var labelsRestored = 0
            val labels = root.optJSONObject("cloneLabels")
            if (labels != null) {
                val keys = labels.keys()
                while (keys.hasNext()) {
                    val key = keys.next()
                    val name = labels.optString(key).trim()
                    if (name.isNotEmpty() && CloneStore.clone(key) != null) {
                        CloneStore.renameClone(key, name)
                        labelsRestored++
                    }
                }
            }

            RestoreSummary(favAdded, badgesRestored, labelsRestored)
        } catch (_: Exception) {
            null
        }
    }
}
