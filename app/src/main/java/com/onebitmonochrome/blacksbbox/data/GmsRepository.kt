package com.onebitmonochrome.blacksbbox.data

import com.onebitmonochrome.blacksbbox.R
import com.onebitmonochrome.blacksbbox.bean.GmsBean
import com.onebitmonochrome.blacksbbox.util.getString
import top.niunaijun.blackbox.BlackBoxCore

object GmsRepository {
    enum class Action { ENABLE, DISABLE, WIPE }

    private val core get() = BlackBoxCore.get()

    /** Active clone userIds belonging to each group, deduplicated per userId. */
    private fun activeUserIds(groupId: Long): Set<Int> {
        val live = runCatching { core.users.map { it.id }.toSet() }.getOrDefault(emptySet())
        if (live.isEmpty()) return emptySet()
        val clones = CloneStore.groupClones(groupId)
        val result = LinkedHashSet<Int>()
        for (c in clones) {
            if (c.userId in live && !CloneStore.isHelper(c.packageName)) {
                if (runCatching { core.isInstalled(c.packageName, c.userId) }.getOrDefault(false)) {
                    result.add(c.userId)
                }
            }
        }
        return result
    }

    fun list(): List<GmsBean> {
        return CloneStore.groups().map { group ->
            val ids = activeUserIds(group.id)
            val total = ids.size
            val installed = ids.count { id -> runCatching { core.isInstallGms(id) }.getOrDefault(false) }
            val enabled = group.gmsEnabled ?: (total > 0 && installed == total)
            val traces = installed > 0 || ids.any { id -> runCatching { core.hasGmsTraces(id) }.getOrDefault(false) }
            GmsBean(group.id, getString(R.string.gms_manager), enabled, installed, total, traces)
        }
    }

    fun change(groupId: Long, action: Action): String? {
        if (CloneStore.groups().none { it.id == groupId }) return getString(R.string.gms_apply_failed)
        val ids = activeUserIds(groupId)
        if (action == Action.ENABLE && !core.isSupportGms) return getString(R.string.no_gms)
        CloneStore.setGroupGms(groupId, action == Action.ENABLE)
        return applyTo(ids, action)
    }

    private fun applyTo(ids: Set<Int>, action: Action): String? {
        var failure: String? = null
        for (id in ids) {
            try {
                when (action) {
                    Action.ENABLE -> {
                        if (core.isInstallGms(id)) continue
                        var result = core.installGms(id)
                        if (result == null || !result.success || !core.isInstallGms(id)) {
                            android.util.Log.w("GmsRepository", "installGms first attempt failed for userId=$id: ${result?.msg}, retrying")
                            result = core.installGms(id)
                        }
                        if (result == null || !result.success || !core.isInstallGms(id)) {
                            android.util.Log.e("GmsRepository", "installGms failed for userId=$id: ${result?.msg}")
                            failure = result?.msg?.takeIf { it.isNotBlank() } ?: getString(R.string.gms_apply_failed)
                        }
                    }
                    Action.DISABLE -> {
                        if (core.hasGmsTraces(id) && !core.uninstallGms(id)) {
                            failure = getString(R.string.gms_apply_failed)
                        }
                    }
                    Action.WIPE -> {
                        if (!core.wipeGms(id)) {
                            failure = getString(R.string.gms_apply_failed)
                        }
                    }
                }
            } catch (e: Exception) {
                android.util.Log.e("GmsRepository", "applyTo error userId=$id action=$action: ${e.message}")
                failure = getString(R.string.gms_apply_failed)
            }
        }
        return failure
    }

    fun addClone(userId: Int, pkg: String, label: String?, groupId: Long): String? {
        val group = CloneStore.currentGroup()
        val enabled = group.gmsEnabled == true
        CloneStore.addClone(userId, pkg, label, group.id)
        return if (enabled) applyTo(setOf(userId), Action.ENABLE) else null
    }

    fun move(key: String, target: Long): String? = null

    fun rememberBeforeRemoval(userId: Int) {
        val group = CloneStore.currentGroup()
        if (group.gmsEnabled != null) return
        val ids = activeUserIds(group.id)
        if (ids.isEmpty()) return
        val count = ids.count { runCatching { core.isInstallGms(it) }.getOrDefault(false) }
        if (count == 0 || count == ids.size) {
            CloneStore.setGroupGms(group.id, count > 0)
        }
    }
}
