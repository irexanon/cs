package com.aiyakuaile.clonespace.util

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

/**
 * Persists user-bookmarked Fake-GPS favorite coordinates in SharedPreferences.
 */
object LocationFavoritesStore {

    private const val PREFS_NAME = "fake_location_favorites"
    private const val KEY_LIST = "favorites_json"

    data class FavoriteLocation(
        val id: String,
        val name: String,
        val lat: Double,
        val lon: Double
    )

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun getAll(context: Context): List<FavoriteLocation> {
        val raw = prefs(context).getString(KEY_LIST, null) ?: return emptyList()
        return try {
            val array = JSONArray(raw)
            (0 until array.length()).mapNotNull { i ->
                val obj = array.optJSONObject(i) ?: return@mapNotNull null
                FavoriteLocation(
                    id = obj.optString("id").ifEmpty { UUID.randomUUID().toString() },
                    name = obj.optString("name").ifEmpty { "Saved Pin" },
                    lat = obj.optDouble("lat", 0.0),
                    lon = obj.optDouble("lon", 0.0)
                )
            }
        } catch (e: Exception) {
            emptyList()
        }
    }

    fun add(context: Context, name: String, lat: Double, lon: Double): FavoriteLocation {
        val current = getAll(context).toMutableList()
        val item = FavoriteLocation(
            id = UUID.randomUUID().toString(),
            name = name.trim().ifEmpty { String.format("%.4f, %.4f", lat, lon) },
            lat = lat,
            lon = lon
        )
        current.add(0, item)
        saveAll(context, current)
        return item
    }

    fun remove(context: Context, id: String) {
        val current = getAll(context).filterNot { it.id == id }
        saveAll(context, current)
    }

    private fun saveAll(context: Context, items: List<FavoriteLocation>) {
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
}
