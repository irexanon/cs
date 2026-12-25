package com.silospace.app.app

import android.annotation.SuppressLint
import android.app.Activity
import android.app.Application
import android.os.Bundle
import android.app.ActivityManager
import android.content.Context
import android.os.Process
import android.util.Log
import androidx.appcompat.app.AppCompatDelegate
import com.silospace.engine.CloneSpaceCore
import com.silospace.app.util.AppLockManager
import com.silospace.app.view.lock.LockActivity
import com.silospace.app.view.main.ShortcutActivity
import com.silospace.app.view.main.WelcomeActivity
import com.silospace.app.view.switcher.FloatingSwitcherManager


class App : Application() {

    companion object {

        @SuppressLint("StaticFieldLeak")
        @Volatile
        private lateinit var mContext: Context

        @JvmStatic
        fun getContext(): Context {
            return mContext
        }
    }

    override fun attachBaseContext(base: Context?) {
        try {
            super.attachBaseContext(base)

            try {
                CloneSpaceCore.get().onBeforeMainApplicationAttach(this, base)
            } catch (e: Exception) {
                Log.e("App", "Error in onBeforeMainApplicationAttach: ${e.message}")
            }

            mContext = base!!

            try {
                AppManager.doAttachBaseContext(base)
            } catch (e: Exception) {
                Log.e("App", "Error in doAttachBaseContext: ${e.message}")
            }

            try {

                CloneSpaceCore.get().onAfterMainApplicationAttach(this, base)

            } catch (e: Exception) {

                Log.e("App", "Error in onAfterMainApplicationAttach: ${e.message}")

            }
        } catch (e: Exception) {
            Log.e("App", "Critical error in attachBaseContext: ${e.message}")
            if (base != null) {
                mContext = base
            }
        }
    }

    private var startedHostActivities = 0

    /**
     * Re-lock gate for host UI only. Guest clone activities live in guest
     * processes under their own class names, so they never pass through
     * here; the daemon/engine processes have no activities at all.
     */
    private fun registerAppLockGate() {
        registerActivityLifecycleCallbacks(object : ActivityLifecycleCallbacks {
            override fun onActivityStarted(activity: Activity) {
                if (!isHostUi(activity)) return
                startedHostActivities++
                if (activity !is LockActivity && activity !is WelcomeActivity &&
                    activity !is ShortcutActivity &&
                    AppLockManager.shouldLock(activity)
                ) {
                    activity.startActivity(LockActivity.unlockIntent(activity))
                }
            }

            override fun onActivityStopped(activity: Activity) {
                if (!isHostUi(activity)) return
                startedHostActivities--
                if (startedHostActivities <= 0) {
                    startedHostActivities = 0
                    AppLockManager.onHostUiBackgrounded()
                }
            }

            override fun onActivityCreated(activity: Activity, state: Bundle?) {}
            override fun onActivityResumed(activity: Activity) {}
            override fun onActivityPaused(activity: Activity) {}
            override fun onActivitySaveInstanceState(activity: Activity, state: Bundle) {}
            override fun onActivityDestroyed(activity: Activity) {}
        })
    }

    private fun isHostUi(activity: Activity): Boolean =
        activity.javaClass.name.startsWith("com.silospace.app.view.")

    override fun onCreate() {
        try {
            // UI is designed light (cream) to match the mockup; never follow
            // system dark mode.
            AppCompatDelegate.setDefaultNightMode(AppCompatDelegate.MODE_NIGHT_NO)
            super.onCreate()
            stopGuestsAfterUpgrade()
            registerAppLockGate()
            AppManager.doOnCreate(mContext)
            FloatingSwitcherManager.syncService(this)
        } catch (e: Exception) {
            Log.e("App", "Error in onCreate: ${e.message}")
        }
    }

    /**
     * After a host upgrade, guest slot processes (:p0..:p49) started by
     * the old build keep running old engine code, so fixes never take
     * effect until they die. On version change, stop them all; clones
     * relaunch fresh on next open. Main process only: guest processes
     * also run this Application class and must not kill each other.
     */
    private fun stopGuestsAfterUpgrade() {
        try {
            if (currentProcessName() != packageName) return
            val prefs = getSharedPreferences("host_upgrade", Context.MODE_PRIVATE)
            val current = packageManager.getPackageInfo(packageName, 0).longVersionCode
            val previous = prefs.getLong("version_code", 0L)
            if (previous == current) return
            prefs.edit().putLong("version_code", current).apply()
            if (previous == 0L) return
            val am = getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
            val guestName = Regex(Regex.escape(packageName) + ":p\\d+")
            am.runningAppProcesses.orEmpty()
                .filter { guestName.matches(it.processName) && it.pid != Process.myPid() }
                .forEach { Process.killProcess(it.pid) }
        } catch (e: Exception) {
            Log.e("App", "stopGuestsAfterUpgrade failed: ${e.message}")
        }
    }

    private fun currentProcessName(): String? = try {
        val am = getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        am.runningAppProcesses.orEmpty()
            .firstOrNull { it.pid == Process.myPid() }?.processName
    } catch (e: Exception) {
        null
    }
}
