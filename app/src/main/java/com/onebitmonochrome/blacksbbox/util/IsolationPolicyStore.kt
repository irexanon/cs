package com.onebitmonochrome.blacksbbox.util

import android.content.Context
import android.content.SharedPreferences
import top.niunaijun.blackbox.core.env.SpacePolicyBridge

/**
 * Ported from Silo isolation & permission watcher policy settings.
 * Syncs strict isolation and clipboard guard straight into :Bcore's SpacePolicyBridge.
 */
object IsolationPolicyStore {
    private const val PREFS = "swiftspace_isolation_policy"
    private const val KEY_STRICT_ISOLATION = "strict_cross_space_isolation"
    private const val KEY_CLIPBOARD_GUARD = "clipboard_guard"
    private const val KEY_PERM_WATCHER = "permission_auto_watcher"
    private const val KEY_LAST_WATCH_CHECK = "last_perm_watch_check"
    private const val WATCH_INTERVAL_MS = 12L * 60 * 60 * 1000

    private fun prefs(context: Context): SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun isStrictIsolation(context: Context): Boolean =
        prefs(context).getBoolean(KEY_STRICT_ISOLATION, true)

    fun setStrictIsolation(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_STRICT_ISOLATION, enabled).apply()
        SpacePolicyBridge.setStrictIsolation(context.applicationContext, enabled)
    }

    fun isClipboardGuardEnabled(context: Context): Boolean =
        prefs(context).getBoolean(KEY_CLIPBOARD_GUARD, false)

    fun setClipboardGuardEnabled(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_CLIPBOARD_GUARD, enabled).apply()
        SpacePolicyBridge.setClipboardGuard(context.applicationContext, enabled)
    }

    fun isPermissionWatcherEnabled(context: Context): Boolean =
        prefs(context).getBoolean(KEY_PERM_WATCHER, true)

    fun setPermissionWatcherEnabled(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_PERM_WATCHER, enabled).apply()
    }

    fun syncToBridge(context: Context) {
        val appCtx = context.applicationContext
        SpacePolicyBridge.setStrictIsolation(appCtx, isStrictIsolation(appCtx))
        SpacePolicyBridge.setClipboardGuard(appCtx, isClipboardGuardEnabled(appCtx))
    }

    fun shouldRunPermissionWatch(context: Context): Boolean {
        if (!isPermissionWatcherEnabled(context)) return false
        val last = prefs(context).getLong(KEY_LAST_WATCH_CHECK, 0L)
        return System.currentTimeMillis() - last >= WATCH_INTERVAL_MS
    }

    fun markPermissionWatchRan(context: Context) {
        prefs(context).edit().putLong(KEY_LAST_WATCH_CHECK, System.currentTimeMillis()).apply()
    }
}
