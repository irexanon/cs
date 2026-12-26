package com.onebitmonochrome.blacksbbox.util

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

/**
 * Persists user-bookmarked locations for Fake Location (ported from SiloSpace + Kongye).
 */
object LocationFavoritesStore {

    data class FavoriteLocation(
        val id: String,
        val name: String,
        val lat: Double,
        val lon: Double
    )

    private const val PREFS = "swiftspace_location_favorites"
    private const val KEY_LIST = "favorites"

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun getAll(context: Context): List<FavoriteLocation> {
        val raw = prefs(context).getString(KEY_LIST, null) ?: return emptyList()
        return try {
            val array = JSONArray(raw)
            val result = ArrayList<FavoriteLocation>(array.length())
            for (i in 0 until array.length()) {
                val obj = array.optJSONObject(i) ?: continue
                val id = obj.optString("id").ifBlank { UUID.randomUUID().toString() }
                val name = obj.optString("name").ifBlank { "Saved Spot" }
                val lat = obj.optDouble("lat", Double.NaN)
                val lon = obj.optDouble("lon", Double.NaN)
                if (!lat.isNaN() && !lon.isNaN()) {
                    result.add(FavoriteLocation(id, name, lat, lon))
                }
            }
            result
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun add(context: Context, name: String, lat: Double, lon: Double): FavoriteLocation {
        val cleanName = name.trim().ifBlank { String.format(java.util.Locale.US, "%.4f, %.4f", lat, lon) }
        val entry = FavoriteLocation(UUID.randomUUID().toString(), cleanName, lat, lon)
        val current = getAll(context).toMutableList()
        current.add(0, entry)
        saveAll(context, current)
        return entry
    }

    fun remove(context: Context, id: String) {
        val current = getAll(context).filterNot { it.id == id }
        saveAll(context, current)
    }

    fun saveAll(context: Context, items: List<FavoriteLocation>) {
        val array = JSONArray()
        items.forEach { item ->
            array.put(JSONObject().apply {
                put("id", item.id)
                put("name", item.name)
                put("lat", item.lat)
                put("lon", item.lon)
            })
        }
        prefs(context).edit().putString(KEY_LIST, array.toString()).apply()
    }

    fun toJsonArray(context: Context): JSONArray {
        val array = JSONArray()
        getAll(context).forEach { item ->
            array.put(JSONObject().apply {
                put("id", item.id)
                put("name", item.name)
                put("lat", item.lat)
                put("lon", item.lon)
            })
        }
        return array
    }

    fun mergeFromJsonArray(context: Context, array: JSONArray): Int {
        val existing = getAll(context).toMutableList()
        val existingKeys = existing.map { "${it.name}:${"%.4f".format(java.util.Locale.US, it.lat)}:${"%.4f".format(java.util.Locale.US, it.lon)}" }.toMutableSet()
        var added = 0
        for (i in 0 until array.length()) {
            val obj = array.optJSONObject(i) ?: continue
            val name = obj.optString("name").trim()
            val lat = obj.optDouble("lat", Double.NaN)
            val lon = obj.optDouble("lon", Double.NaN)
            if (name.isEmpty() || lat.isNaN() || lon.isNaN()) continue
            val sig = "$name:${"%.4f".format(java.util.Locale.US, lat)}:${"%.4f".format(java.util.Locale.US, lon)}"
            if (sig !in existingKeys) {
                existing.add(FavoriteLocation(obj.optString("id").ifBlank { UUID.randomUUID().toString() }, name, lat, lon))
                existingKeys.add(sig)
                added++
            }
        }
        if (added > 0) saveAll(context, existing)
        return added
    }
}
