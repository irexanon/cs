package com.silospace.app.view.switcher

import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.os.Process
import android.provider.Settings
import android.util.Log
import androidx.core.content.ContextCompat
import androidx.preference.PreferenceManager

object FloatingSwitcherManager {

    private const val TAG = "FloatingSwitcherManager"
    const val PREF_KEY_ENABLED = "floating_switcher_enable"

    fun isEnabled(context: Context): Boolean = try {
        PreferenceManager.getDefaultSharedPreferences(context.applicationContext)
            .getBoolean(PREF_KEY_ENABLED, false)
    } catch (_: Throwable) {
        false
    }

    fun setEnabled(context: Context, enabled: Boolean) {
        try {
            PreferenceManager.getDefaultSharedPreferences(context.applicationContext)
                .edit()
                .putBoolean(PREF_KEY_ENABLED, enabled)
                .apply()
        } catch (t: Throwable) {
            Log.w(TAG, "Failed to persist floating switcher preference: ${t.message}")
        }
    }

    fun hasOverlayPermission(context: Context): Boolean = try {
        Settings.canDrawOverlays(context)
    } catch (_: Throwable) {
        false
    }

    fun start(context: Context) {
        val appCtx = context.applicationContext
        if (!isMainHostProcess(appCtx)) return
        if (!hasOverlayPermission(appCtx)) return
        try {
            val intent = Intent(appCtx, FloatingSwitcherService::class.java)
            ContextCompat.startForegroundService(appCtx, intent)
        } catch (t: Throwable) {
            Log.w(TAG, "Unable to start FloatingSwitcherService: ${t.message}")
        }
    }

    fun stop(context: Context) {
        val appCtx = context.applicationContext
        try {
            appCtx.stopService(Intent(appCtx, FloatingSwitcherService::class.java))
        } catch (t: Throwable) {
            Log.w(TAG, "Unable to stop FloatingSwitcherService: ${t.message}")
        }
    }

    fun syncService(context: Context) {
        val appCtx = context.applicationContext
        if (!isMainHostProcess(appCtx)) return
        if (isEnabled(appCtx) && hasOverlayPermission(appCtx)) {
            start(appCtx)
        } else {
            stop(appCtx)
        }
    }

    private fun isMainHostProcess(context: Context): Boolean {
        val procName = currentProcessName(context) ?: return true
        return procName == context.packageName
    }

    private fun currentProcessName(context: Context): String? = try {
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        am?.runningAppProcesses?.firstOrNull { it.pid == Process.myPid() }?.processName
    } catch (_: Throwable) {
        null
    }
}
