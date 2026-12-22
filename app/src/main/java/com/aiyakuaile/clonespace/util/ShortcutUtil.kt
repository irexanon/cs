package com.aiyakuaile.clonespace.util

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.ShortcutInfo
import android.content.pm.ShortcutManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.Drawable
import android.graphics.drawable.Icon
import android.os.Handler
import android.os.Looper
import android.util.Log
import com.afollestad.materialdialogs.MaterialDialog
import com.afollestad.materialdialogs.input.input
import com.aiyakuaile.clonespace.R
import com.aiyakuaile.clonespace.app.App
import com.aiyakuaile.clonespace.app.AppManager
import com.aiyakuaile.clonespace.bean.AppInfo
import com.aiyakuaile.clonespace.util.ContextUtil.openAppSystemSettings
import com.aiyakuaile.clonespace.engine.utils.compat.CloneDisplayName
import com.aiyakuaile.clonespace.view.main.ShortcutActivity
import com.aiyakuaile.clonespace.view.main.WelcomeActivity
import java.lang.ref.WeakReference

/** Receives the system callback once a pinned shortcut is actually placed. */
class ShortcutResultReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        toast(R.string.shortcut_created)
    }
}

object ShortcutUtil {

    private const val TAG = "ShortcutUtil"
    private const val ICON_SIZE = 192
    private const val VERIFY_DELAY_MS = 4000L

    fun createShortcut(context: Context, userID: Int, info: AppInfo) {
        // Prefill the existing desktop name when re-creating (rename path);
        // info.name already resolves desktop-name-first on the home grid,
        // so only append the space suffix for a first-time shortcut.
        val existing = CloneDisplayName.get(context, userID, info.packageName)
        val labelName = existing ?: (info.name + userID)
        MaterialDialog(context).show {
            title(res = R.string.app_shortcut)
            input(
                hintRes = R.string.shortcut_name,
                prefill = labelName
            ) { _, input ->
                val label = input.toString().trim().ifEmpty { labelName }
                // Persist as the clone's desktop display name: home grid
                // and recents card read the same name.
                CloneDisplayName.set(context, userID, info.packageName, label)
                requestPin(context, userID, info, label)
            }
            positiveButton(R.string.done)
            negativeButton(R.string.cancel)
        }
    }

    private fun requestPin(context: Context, userID: Int, info: AppInfo, label: String) {
        val launchIntent = Intent(context, ShortcutActivity::class.java)
            .setAction(Intent.ACTION_MAIN)
            .addCategory(Intent.CATEGORY_DEFAULT)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
            .putExtra("pkg", info.packageName)
            .putExtra("userId", userID)
        val resolvedIcon = CloneCustomization.resolveIcon(context, userID, info.packageName, info.icon)
        val iconBitmap = renderIcon(context, resolvedIcon)

        val shortcutManager = context.getSystemService(ShortcutManager::class.java)
        val shortcutId = info.packageName + "_" + userID
        var requested = false
        try {
            if (shortcutManager != null && shortcutManager.isRequestPinShortcutSupported) {
                // Associate the shortcut with the launcher activity
                // (MAIN/LAUNCHER); some OEM launchers silently drop pinned
                // shortcuts bound to a non-launcher activity. The intent
                // still targets ShortcutActivity with pkg/userId extras.
                val shortcut = ShortcutInfo.Builder(context, shortcutId)
                    .setActivity(ComponentName(context, WelcomeActivity::class.java))
                    .setIntent(launchIntent)
                    .setShortLabel(label)
                    .setLongLabel(label)
                    .setIcon(Icon.createWithBitmap(iconBitmap))
                    .build()
                val callback = PendingIntent.getBroadcast(
                    context,
                    (info.packageName + userID).hashCode(),
                    Intent(context, ShortcutResultReceiver::class.java),
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
                requested = shortcutManager.requestPinShortcut(shortcut, callback.intentSender)
                Log.d(TAG, "requestPinShortcut(${info.packageName}, user=$userID) -> $requested")
            } else {
                Log.w(TAG, "Pinned shortcuts not supported by default launcher")
            }
        } catch (e: Exception) {
            Log.e(TAG, "requestPinShortcut failed", e)
        }

        if (!requested) {
            // Some OEM launchers ignore the pin API unless their own
            // "create desktop shortcut" permission is granted, but still
            // honour the legacy broadcast. Try it, then tell the user
            // where to grant the permission instead of failing silently.
            sendLegacyShortcutBroadcast(context, launchIntent, label, iconBitmap)
            showAllowPermissionDialog(context)
        } else {
            // OEM launchers may return true yet silently drop the shortcut
            // when their "create desktop shortcut" permission is off.
            // Verify placement shortly after and guide the user if absent.
            verifyPinnedOrGuide(context, shortcutId)
        }
    }

    private fun verifyPinnedOrGuide(context: Context, shortcutId: String) {
        val appContext = context.applicationContext
        val activityRef = WeakReference(context)
        Handler(Looper.getMainLooper()).postDelayed({
            val pinned = try {
                appContext.getSystemService(ShortcutManager::class.java)
                    ?.pinnedShortcuts
                    ?.any { it.id == shortcutId } == true
            } catch (e: Exception) {
                Log.e(TAG, "pinnedShortcuts query failed", e)
                true // unknown: do not nag
            }
            if (pinned) return@postDelayed
            val ctx = activityRef.get() ?: return@postDelayed
            if (ctx is android.app.Activity && (ctx.isFinishing || ctx.isDestroyed)) {
                return@postDelayed
            }
            Log.w(TAG, "Shortcut $shortcutId not pinned after request; guiding to permission")
            showAllowPermissionDialog(ctx)
        }, VERIFY_DELAY_MS)
    }

    private fun sendLegacyShortcutBroadcast(
        context: Context,
        launchIntent: Intent,
        label: String,
        iconBitmap: Bitmap
    ) {
        try {
            val intent = Intent("com.android.launcher.action.INSTALL_SHORTCUT").apply {
                putExtra(Intent.EXTRA_SHORTCUT_INTENT, launchIntent)
                putExtra(Intent.EXTRA_SHORTCUT_NAME, label)
                putExtra(Intent.EXTRA_SHORTCUT_ICON, iconBitmap)
                putExtra("duplicate", false)
            }
            context.sendBroadcast(intent)
        } catch (e: Exception) {
            Log.e(TAG, "Legacy shortcut broadcast failed", e)
        }
    }

    /** Render any icon drawable (incl. adaptive icons) to a fixed-size bitmap. */
    private fun renderIcon(context: Context, icon: Drawable?): Bitmap {
        val drawable = icon ?: try {
            context.packageManager.getApplicationIcon(context.packageName)
        } catch (e: Exception) {
            null
        }
        val bitmap = Bitmap.createBitmap(ICON_SIZE, ICON_SIZE, Bitmap.Config.ARGB_8888)
        if (drawable != null) {
            try {
                val canvas = Canvas(bitmap)
                drawable.setBounds(0, 0, ICON_SIZE, ICON_SIZE)
                drawable.draw(canvas)
            } catch (e: Exception) {
                Log.e(TAG, "Failed to render shortcut icon", e)
            }
        }
        return bitmap
    }

    private fun showAllowPermissionDialog(context: Context) {
        if (!AppManager.mCloneSpaceLoader.showShortcutPermissionDialog()) {
            toast(R.string.cannot_create_shortcut)
            return
        }

        MaterialDialog(context).show {
            title(R.string.try_add_shortcut)
            message(R.string.add_shortcut_fail_msg)
            positiveButton(R.string.done)
            negativeButton(R.string.permission_setting) {
                App.getContext().openAppSystemSettings()
            }

            neutralButton(R.string.no_reminders) {
                AppManager.mCloneSpaceLoader.invalidShortcutPermissionDialog(false)
            }
        }
    }
}
