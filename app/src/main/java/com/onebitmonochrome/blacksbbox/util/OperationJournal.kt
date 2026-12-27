package com.onebitmonochrome.blacksbbox.util

import android.content.Context
import android.util.Log
import com.onebitmonochrome.blacksbbox.data.CloneStore
import org.json.JSONArray
import org.json.JSONObject
import top.niunaijun.blackbox.BlackBoxCore
import java.io.File
import java.util.UUID

/**
 * Ported from AppTwin's FileGroupOperationJournal & DeletedGroupCleanup.
 * Persists destructive operations (clear clone, delete space, uninstall) so interrupted
 * tasks are safely recovered or cleaned up on the next app startup.
 */
object OperationJournal {

    private const val TAG = "OperationJournal"
    private const val FILE_NAME = "pending_ops.json"

    enum class Kind {
        CLEAR_CLONE,
        UNINSTALL_CLONE,
        DELETE_SPACE
    }

    data class Record(
        val id: String,
        val kind: Kind,
        val userId: Int,
        val packageName: String,
        val groupId: Long,
        val createdAt: Long
    )

    private val lock = Any()

    fun begin(context: Context, kind: Kind, userId: Int = -1, packageName: String = "", groupId: Long = -1L): String {
        val id = UUID.randomUUID().toString()
        synchronized(lock) {
            val list = loadLocked(context).toMutableList()
            list += Record(id, kind, userId, packageName, groupId, System.currentTimeMillis())
            saveLocked(context, list)
        }
        return id
    }

    fun complete(context: Context, id: String) {
        synchronized(lock) {
            val next = loadLocked(context).filterNot { it.id == id }
            saveLocked(context, next)
        }
    }

    /** Reconciles any operations interrupted by a crash or kill during the previous run. */
    fun recoverPending(context: Context) {
        val pending = synchronized(lock) { loadLocked(context) }
        if (pending.isEmpty()) return
        for (op in pending) {
            runCatching {
                when (op.kind) {
                    Kind.CLEAR_CLONE -> {
                        if (op.userId >= 0 && op.packageName.isNotEmpty()) {
                            BlackBoxCore.getBPackageManager().clearPackage(op.packageName, op.userId)
                        }
                    }
                    Kind.UNINSTALL_CLONE -> {
                        if (op.userId >= 0 && op.packageName.isNotEmpty()) {
                            BlackBoxCore.getBPackageManager().uninstallPackageAsUser(op.packageName, op.userId)
                        }
                    }
                    Kind.DELETE_SPACE -> {
                        if (op.groupId > 0) {
                            val g = CloneStore.groups().firstOrNull { it.id == op.groupId }
                            if (g != null && CloneStore.cloneCount(g.id) == 0) {
                                CloneStore.deleteGroup(g.id)
                            }
                        }
                    }
                }
                Log.i(TAG, "Recovered interrupted op: ${op.kind} (${op.packageName})")
            }.onFailure {
                Log.w(TAG, "Recovery skipped for ${op.kind}: ${it.message}")
            }
            complete(context, op.id)
        }
    }

    private fun file(context: Context): File =
        File(context.applicationContext.noBackupFilesDir, FILE_NAME)

    private fun loadLocked(context: Context): List<Record> {
        val f = file(context)
        if (!f.exists()) return emptyList()
        return runCatching {
            val arr = JSONArray(f.readText(Charsets.UTF_8))
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val kind = runCatching { Kind.valueOf(o.optString("kind")) }.getOrNull() ?: continue
                    add(
                        Record(
                            id = o.optString("id"),
                            kind = kind,
                            userId = o.optInt("userId", -1),
                            packageName = o.optString("pkg"),
                            groupId = o.optLong("groupId", -1L),
                            createdAt = o.optLong("ts")
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    private fun saveLocked(context: Context, list: List<Record>) {
        val f = file(context)
        if (list.isEmpty()) {
            f.delete()
            return
        }
        val arr = JSONArray()
        for (r in list) {
            arr.put(
                JSONObject()
                    .put("id", r.id)
                    .put("kind", r.kind.name)
                    .put("userId", r.userId)
                    .put("pkg", r.packageName)
                    .put("groupId", r.groupId)
                    .put("ts", r.createdAt)
            )
        }
        f.writeText(arr.toString(), Charsets.UTF_8)
    }
}
