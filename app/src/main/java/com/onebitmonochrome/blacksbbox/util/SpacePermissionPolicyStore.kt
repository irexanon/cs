package com.onebitmonochrome.blacksbbox.util

import android.content.Context
import top.niunaijun.blackbox.core.env.SpacePolicyBridge

/**
 * Persists per-clone permission preferences (AppTwin-style space-scoped toggles)
 * AND syncs them straight into :Bcore's SpacePolicyBridge so runtime hooks enforce them.
 */
object SpacePermissionPolicyStore {
    private const val PREFS = "space_permission_policies"

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    private fun key(userId: Int, packageName: String, permission: String) =
        "u$userId:$packageName:$permission"

    fun isAllowed(context: Context, userId: Int, packageName: String, permission: String): Boolean =
        prefs(context).getBoolean(key(userId, packageName, permission), true)

    fun setAllowed(context: Context, userId: Int, packageName: String, permission: String, allowed: Boolean) {
        prefs(context).edit().putBoolean(key(userId, packageName, permission), allowed).apply()
        SpacePolicyBridge.setPermissionAllowed(context.applicationContext, userId, packageName, permission, allowed)
    }

    fun clearForClone(context: Context, userId: Int, packageName: String) {
        val prefix = "u$userId:$packageName:"
        val sp = prefs(context)
        val editor = sp.edit()
        sp.all.keys.filter { it.startsWith(prefix) }.forEach { editor.remove(it) }
        editor.apply()
        SpacePolicyBridge.clearClonePolicies(context.applicationContext, userId, packageName)
    }

    /** Re-pushes any previously saved deny entries into SpacePolicyBridge on startup. */
    fun syncAllToBridge(context: Context) {
        val appCtx = context.applicationContext
        val all = prefs(appCtx).all
        for ((k, v) in all) {
            if (v != false || !k.startsWith("u")) continue
            val parts = k.split(":", limit = 3)
            if (parts.size != 3) continue
            val userId = parts[0].removePrefix("u").toIntOrNull() ?: continue
            SpacePolicyBridge.setPermissionAllowed(appCtx, userId, parts[1], parts[2], false)
        }
    }
}
