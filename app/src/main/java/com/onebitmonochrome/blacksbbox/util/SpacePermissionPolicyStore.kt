package com.onebitmonochrome.blacksbbox.util

import android.content.Context

/**
 * Persists per-clone permission preferences (AppTwin-style space-scoped toggles).
 * Default is allowed (true); users can explicitly deny individual permissions per clone.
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
    }

    fun clearForClone(context: Context, userId: Int, packageName: String) {
        val prefix = "u$userId:$packageName:"
        val sp = prefs(context)
        val editor = sp.edit()
        sp.all.keys.filter { it.startsWith(prefix) }.forEach { editor.remove(it) }
        editor.apply()
    }
}
