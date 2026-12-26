package com.silospace.app.util

import android.content.Context
import android.util.Log
import com.silospace.engine.CloneSpaceCore
import com.silospace.engine.core.GmsCore
import com.silospace.engine.utils.compat.CloneDisplayName
import com.silospace.app.util.independent.IndependentStore

/**
 * Clone-name uniqueness inside one space. A name is taken when any
 * existing clone in the space already shows it — virtual clones
 * (custom name, else original label) and independent shell copies
 * (custom name, else original label with the legacy instance suffix)
 * alike — so two cards in one space never carry the same name.
 * [uniqueName] appends " 2", " 3", ... until the name is free.
 */
object CloneNaming {

    private const val TAG = "CloneNaming"

    /**
     * [desired] made unique in [userId]'s space, or null when blank.
     * [excludePackage]/[excludeInstance] skip the clone being renamed
     * (instance 0 = virtual, >= 1 = independent copy) so keeping its
     * own current name is not treated as a collision.
     */
    fun uniqueName(
        ctx: Context,
        userId: Int,
        desired: String?,
        excludePackage: String? = null,
        excludeInstance: Int = 0
    ): String? {
        val base = desired?.trim().orEmpty()
        if (base.isEmpty()) return null
        val taken = existingNames(ctx, userId, excludePackage, excludeInstance)
        if (taken.none { it.equals(base, ignoreCase = true) }) return base
        var suffix = 2
        while (true) {
            val candidate = "$base $suffix"
            if (taken.none { it.equals(candidate, ignoreCase = true) }) {
                return candidate
            }
            suffix++
        }
    }

    private fun existingNames(
        ctx: Context,
        userId: Int,
        excludePackage: String?,
        excludeInstance: Int
    ): Set<String> {
        val names = mutableSetOf<String>()
        // A shell uninstalled from the desktop frees its name too:
        // prune stale records (and their stored names) before reading
        // the stored-name set below, or the dead name would still
        // force a " 2" suffix on the next clone.
        try {
            IndependentStore.pruneUninstalled(ctx)
        } catch (e: Exception) {
            Log.w(TAG, "pruneUninstalled failed: ${e.message}")
        }
        // Stored names cover clones whose original app is gone, plus
        // names reserved by a creation still in flight.
        try {
            names.addAll(CloneDisplayName.namesInSpace(ctx, userId))
            for (slot in VirtualCloneStore.listSlots(ctx, userId)) {
                names.addAll(CloneDisplayName.namesInSpace(ctx, slot.slotUserId))
            }
        } catch (e: Exception) {
            Log.w(TAG, "namesInSpace failed: ${e.message}")
        }
        if (excludePackage != null) {
            // The renamed clone's own stored name must not block itself;
            // other clones sharing that string still count via the
            // enumeration below.
            try {
                CloneDisplayName.get(ctx, userId, excludePackage, excludeInstance)
                    ?.let { names.remove(it) }
            } catch (e: Exception) {
                Log.w(TAG, "exclude name lookup failed: ${e.message}")
            }
        }
        // Virtual clones without a custom name show their original label
        // (both primary space clones and multi-clone sub-slots).
        try {
            val core = CloneSpaceCore.get()
            val virtualUserIds = mutableListOf(userId)
            for (slot in VirtualCloneStore.listSlots(ctx, userId)) {
                virtualUserIds.add(slot.slotUserId)
            }
            for (uid in virtualUserIds) {
                for (info in core.getInstalledApplications(0, uid)) {
                    if (GmsCore.isGoogleAppOrService(info.packageName)) continue
                    if (uid == userId && info.packageName == excludePackage && excludeInstance == 0) continue
                    val shown = CloneDisplayName.get(ctx, uid, info.packageName)
                        ?: try {
                            CloneSpaceCore.getPackageManager()
                                .getApplicationLabel(info).toString()
                        } catch (e: Exception) {
                            info.packageName
                        }
                    if (shown.isNotBlank()) names.add(shown.trim())
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "virtual name scan failed: ${e.message}")
        }
        // Independent copies likewise (legacy label carries the instance
        // number from the second copy on; see AppsFragment).
        try {
            val pm = ctx.packageManager
            for (instance in IndependentStore.listInstances(ctx, userId)) {
                if (instance.orig == excludePackage &&
                    instance.instance == excludeInstance
                ) {
                    continue
                }
                val stored = CloneDisplayName.get(
                    ctx, userId, instance.orig, instance.instance
                )
                if (stored != null) {
                    if (stored.isNotBlank()) names.add(stored.trim())
                } else {
                    try {
                        val label = pm.getApplicationLabel(
                            pm.getApplicationInfo(instance.orig, 0)
                        ).toString()
                        // Legacy copy: home card shows the plain label
                        // (+ number), desktop shell shows label + 分身
                        // (+ number). Both are taken.
                        names.add(
                            if (instance.instance >= 2) {
                                "$label ${instance.instance}"
                            } else label
                        )
                        names.add(
                            label + "分身" +
                                if (instance.instance >= 2) {
                                    instance.instance.toString()
                                } else ""
                        )
                    } catch (e: Exception) {
                        names.add(instance.orig)
                    }
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "independent name scan failed: ${e.message}")
        }
        return names
    }
}
