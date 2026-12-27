package com.onebitmonochrome.blacksbbox.util

import android.content.Context
import android.util.Log
import org.json.JSONObject
import top.niunaijun.blackbox.BlackBoxCore
import java.io.File

/**
 * Multi-process-safe store for per-clone Fake Location motion settings
 * (radius jitter, walk/drive simulation, floating GPS joystick, and saved place label).
 *
 * Persisted as a small JSON file inside the shared app filesDir so both the host UI
 * and cloned guest processes (which share host UID) can read consistent values without
 * touching Mikan's core engine.
 */
object LocationMotionPrefs {

    private const val TAG = "LocationMotionPrefs"
    private const val FILE_NAME = "swiftspace_location_motion.json"

    const val MOVE_STATIC = 0
    const val MOVE_WALK = 1
    const val MOVE_DRIVE = 2
    const val MOVE_CYCLE = 3

    data class CloneLocationConfig(
        val radiusMeters: Float = 0f,
        val moveMode: Int = MOVE_STATIC,
        val joystickEnabled: Boolean = false,
        val placeLabel: String = ""
    )

    private fun storeFile(context: Context? = null): File {
        val ctx = runCatching { BlackBoxCore.getContext() }.getOrNull() ?: context
        val dir = ctx?.filesDir ?: File("/data/local/tmp")
        return File(dir, FILE_NAME)
    }

    private fun key(userId: Int, packageName: String) = "$userId:$packageName"

    @Synchronized
    private fun readRoot(context: Context? = null): JSONObject {
        return try {
            val f = storeFile(context)
            if (!f.exists()) JSONObject() else JSONObject(f.readText())
        } catch (e: Exception) {
            Log.w(TAG, "Failed to read location motion config: ${e.message}")
            JSONObject()
        }
    }

    @Synchronized
    private fun writeRoot(root: JSONObject, context: Context? = null) {
        try {
            val f = storeFile(context)
            val tmp = File(f.parentFile, "$FILE_NAME.tmp")
            tmp.writeText(root.toString())
            if (!tmp.renameTo(f)) {
                f.writeText(root.toString())
                tmp.delete()
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to write location motion config: ${e.message}")
        }
    }

    fun getConfig(userId: Int, packageName: String, context: Context? = null): CloneLocationConfig {
        val root = readRoot(context)
        val clones = root.optJSONObject("clones") ?: return CloneLocationConfig(
            joystickEnabled = root.optBoolean("global_joystick", false)
        )
        val obj = clones.optJSONObject(key(userId, packageName)) ?: return CloneLocationConfig(
            joystickEnabled = root.optBoolean("global_joystick", false)
        )
        return CloneLocationConfig(
            radiusMeters = obj.optDouble("radius", 0.0).toFloat(),
            moveMode = obj.optInt("moveMode", MOVE_STATIC),
            joystickEnabled = if (obj.has("joystick")) obj.optBoolean("joystick", false)
                else root.optBoolean("global_joystick", false),
            placeLabel = obj.optString("label", "")
        )
    }

    fun setRadiusMeters(userId: Int, packageName: String, radiusMeters: Float, context: Context? = null) {
        updateEntry(userId, packageName, context) { put("radius", radiusMeters.toDouble()) }
    }

    fun setMoveMode(userId: Int, packageName: String, moveMode: Int, context: Context? = null) {
        updateEntry(userId, packageName, context) { put("moveMode", moveMode) }
    }

    fun setJoystickEnabled(userId: Int, packageName: String, enabled: Boolean, context: Context? = null) {
        updateEntry(userId, packageName, context) { put("joystick", enabled) }
    }

    fun setPlaceLabel(userId: Int, packageName: String, label: String, context: Context? = null) {
        updateEntry(userId, packageName, context) { put("label", label.trim().take(36)) }
    }

    fun getGlobalJoystickDefault(context: Context? = null): Boolean {
        return readRoot(context).optBoolean("global_joystick", false)
    }

    fun setGlobalJoystickDefault(enabled: Boolean, context: Context? = null) {
        val root = readRoot(context)
        root.put("global_joystick", enabled)
        writeRoot(root, context)
    }

    fun clearClone(userId: Int, packageName: String, context: Context? = null) {
        val root = readRoot(context)
        val clones = root.optJSONObject("clones") ?: return
        clones.remove(key(userId, packageName))
        writeRoot(root, context)
    }

    fun exportJson(context: Context? = null): JSONObject = readRoot(context)

    fun importJson(json: JSONObject, context: Context? = null) {
        val current = readRoot(context)
        if (json.has("global_joystick")) {
            current.put("global_joystick", json.optBoolean("global_joystick", false))
        }
        val incomingClones = json.optJSONObject("clones")
        if (incomingClones != null) {
            val target = current.optJSONObject("clones") ?: JSONObject().also { current.put("clones", it) }
            val keys = incomingClones.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                val entry = incomingClones.optJSONObject(k) ?: continue
                target.put(k, entry)
            }
        }
        writeRoot(current, context)
    }

    private fun updateEntry(
        userId: Int,
        packageName: String,
        context: Context? = null,
        block: JSONObject.() -> Unit
    ) {
        val root = readRoot(context)
        val clones = root.optJSONObject("clones") ?: JSONObject().also { root.put("clones", it) }
        val k = key(userId, packageName)
        val entry = clones.optJSONObject(k) ?: JSONObject()
        entry.block()
        clones.put(k, entry)
        writeRoot(root, context)
    }
}
