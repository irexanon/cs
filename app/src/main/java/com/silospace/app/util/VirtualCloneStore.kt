package com.silospace.app.util

import android.content.Context
import android.util.Log
import com.silospace.engine.CloneSpaceCore

/**
 * Tracks extra virtual-clone sub-slots inside a space so users can create
 * unlimited isolated virtual clones of the same app on the same home grid
 * without cluttering the space tab bar.
 *
 * The first virtual clone of a package inside space `S` lives directly in
 * engine `userId = S` (100% backwards-compatible). Every additional virtual
 * clone of that package inside space `S` gets its own isolated engine user
 * (`slotUserId >= SLOT_USER_ID_START`), with its own data directory,
 * DeviceProfile, display name, icon customization, and running state.
 */
object VirtualCloneStore {
    private const val TAG = "VirtualCloneStore"
    private const val PREFS_NAME = "virtual_clone_slots"
    private const val KEY_NEXT_SLOT = "next_slot_id"
    private const val PREFIX_SPACE = "slots_"

    /** Engine userIds at or above this threshold are hidden sub-slots, never shown as space tabs. */
    const val SLOT_USER_ID_START = 1000

    data class Slot(
        val spaceId: Int,
        val packageName: String,
        val slotUserId: Int
    )

    fun isSlotUserId(userId: Int): Boolean = userId >= SLOT_USER_ID_START

    private fun prefs(ctx: Context) =
        ctx.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    @Synchronized
    fun listSlots(ctx: Context, spaceId: Int): List<Slot> {
        val raw = prefs(ctx).getString("$PREFIX_SPACE$spaceId", null).orEmpty()
        if (raw.isBlank()) return emptyList()
        val result = mutableListOf<Slot>()
        for (entry in raw.split(",")) {
            val idx = entry.lastIndexOf(':')
            if (idx <= 0 || idx >= entry.length - 1) continue
            val pkg = entry.substring(0, idx).trim()
            val uid = entry.substring(idx + 1).trim().toIntOrNull() ?: continue
            if (pkg.isNotEmpty() && uid >= SLOT_USER_ID_START) {
                result.add(Slot(spaceId, pkg, uid))
            }
        }
        return result
    }

    @Synchronized
    fun listSlotsForPackage(ctx: Context, spaceId: Int, packageName: String): List<Slot> {
        return listSlots(ctx, spaceId).filter { it.packageName == packageName }
    }

    @Synchronized
    fun allocateSlot(ctx: Context, spaceId: Int, packageName: String): Int {
        val sp = prefs(ctx)
        val usedEngineIds = try {
            CloneSpaceCore.get().users.map { it.id }.toSet()
        } catch (e: Exception) {
            Log.w(TAG, "Failed to query engine users during slot allocation: ${e.message}")
            emptySet()
        }
        val usedStoredIds = allSlotUserIdsLocked(sp)
        var candidate = sp.getInt(KEY_NEXT_SLOT, SLOT_USER_ID_START).coerceAtLeast(SLOT_USER_ID_START)
        while (candidate in usedEngineIds || candidate in usedStoredIds) {
            candidate++
        }
        val current = listSlots(ctx, spaceId).toMutableList()
        current.add(Slot(spaceId, packageName, candidate))
        sp.edit()
            .putInt(KEY_NEXT_SLOT, candidate + 1)
            .putString("$PREFIX_SPACE$spaceId", encode(current))
            .commit()
        return candidate
    }

    @Synchronized
    fun updateSlotPackage(ctx: Context, spaceId: Int, slotUserId: Int, packageName: String) {
        if (packageName.isBlank()) return
        val current = listSlots(ctx, spaceId).map {
            if (it.slotUserId == slotUserId) it.copy(packageName = packageName) else it
        }
        prefs(ctx).edit()
            .putString("$PREFIX_SPACE$spaceId", encode(current))
            .commit()
    }

    @Synchronized
    fun removeSlot(ctx: Context, spaceId: Int, slotUserId: Int) {
        val current = listSlots(ctx, spaceId).filterNot { it.slotUserId == slotUserId }
        prefs(ctx).edit()
            .putString("$PREFIX_SPACE$spaceId", encode(current))
            .commit()
    }

    @Synchronized
    fun removeSlotByUserId(ctx: Context, slotUserId: Int) {
        val sp = prefs(ctx)
        val editor = sp.edit()
        var changed = false
        for ((key, value) in sp.all) {
            if (!key.startsWith(PREFIX_SPACE) || value !is String) continue
            val spaceId = key.removePrefix(PREFIX_SPACE).toIntOrNull() ?: continue
            val list = listSlots(ctx, spaceId)
            val filtered = list.filterNot { it.slotUserId == slotUserId }
            if (filtered.size != list.size) {
                editor.putString(key, encode(filtered))
                changed = true
            }
        }
        if (changed) editor.commit()
    }

    @Synchronized
    fun findSpaceForSlot(ctx: Context, slotUserId: Int): Int {
        if (!isSlotUserId(slotUserId)) return slotUserId
        val sp = prefs(ctx)
        for ((key, value) in sp.all) {
            if (!key.startsWith(PREFIX_SPACE) || value !is String) continue
            val spaceId = key.removePrefix(PREFIX_SPACE).toIntOrNull() ?: continue
            if (listSlots(ctx, spaceId).any { it.slotUserId == slotUserId }) {
                return spaceId
            }
        }
        return 0
    }

    @Synchronized
    fun clearSpace(ctx: Context, spaceId: Int) {
        val slots = listSlots(ctx, spaceId)
        prefs(ctx).edit().remove("$PREFIX_SPACE$spaceId").commit()
        val core = try {
            CloneSpaceCore.get()
        } catch (_: Exception) {
            null
        }
        for (slot in slots) {
            try {
                core?.deleteUser(slot.slotUserId)
            } catch (e: Exception) {
                Log.w(TAG, "Failed to delete sub-slot user ${slot.slotUserId}: ${e.message}")
            }
        }
    }

    fun countVirtualClones(ctx: Context, spaceId: Int, packageName: String): Int {
        val core = try {
            CloneSpaceCore.get()
        } catch (_: Exception) {
            return 0
        }
        var count = 0
        try {
            if (core.isInstalled(packageName, spaceId)) {
                count++
            }
        } catch (_: Exception) {
        }
        for (slot in listSlotsForPackage(ctx, spaceId, packageName)) {
            try {
                if (core.isInstalled(packageName, slot.slotUserId)) {
                    count++
                }
            } catch (_: Exception) {
            }
        }
        return count
    }

    private fun allSlotUserIdsLocked(sp: android.content.SharedPreferences): Set<Int> {
        val ids = mutableSetOf<Int>()
        for ((key, value) in sp.all) {
            if (!key.startsWith(PREFIX_SPACE) || value !is String) continue
            for (entry in value.split(",")) {
                val idx = entry.lastIndexOf(':')
                if (idx in 1 until entry.length - 1) {
                    entry.substring(idx + 1).trim().toIntOrNull()?.let { ids.add(it) }
                }
            }
        }
        return ids
    }

    private fun encode(slots: List<Slot>): String =
        slots.joinToString(",") { "${it.packageName}:${it.slotUserId}" }
}
