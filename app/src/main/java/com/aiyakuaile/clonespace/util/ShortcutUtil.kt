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
import com.aiyakuaile.clonespace.engine.utils.CloneIconBadge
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
                // Renaming through the shortcut keeps the space-wide
                // uniqueness rule: a duplicate gets a number suffix.
                val label = CloneNaming.uniqueName(
                    context, userID,
                    input.toString().trim().ifEmpty { labelName },
                    excludePackage = info.packageName
                ) ?: labelName
                // Persist as the clone's desktop display name: home grid
                // and recents card read the same name.
                CloneDisplayName.set(context, userID, info.packageName, label)
                requestPin(context, userID, info, label)
            }
            positiveButton(R.string.done)
            negativeButton(R.string.cancel)
        }
    }

    private fun launchIntent(context: Context, userID: Int, packageName: String): Intent =
        Intent(context, ShortcutActivity::class.java)
            .setAction(Intent.ACTION_MAIN)
            .addCategory(Intent.CATEGORY_DEFAULT)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
            .putExtra("pkg", packageName)
            .putExtra("userId", userID)
    private fun buildShortcut(
        context: Context,
        userID: Int,
        packageName: String,
        label: String,
        iconBitmap: Bitmap
    ): ShortcutInfo =
        // Associate the shortcut with the launcher activity
        // (MAIN/LAUNCHER); some OEM launchers silently drop pinned
        // shortcuts bound to a non-launcher activity. The intent
        // still targets ShortcutActivity with pkg/userId extras.
        ShortcutInfo.Builder(context, packageName + "_" + userID)
            .setActivity(ComponentName(context, WelcomeActivity::class.java))
            .setIntent(launchIntent(context, userID, packageName))
            .setShortLabel(label)
            .setLongLabel(label)
            .setIcon(Icon.createWithBitmap(iconBitmap))
            .build()

    /**
     * Refresh every already-pinned clone shortcut in place (custom icon/badge
     * if configured, otherwise original app icon + CloneSpace badge, and
     * current desktop name).
     * Safe to call on a background thread; failures are logged only.
     */
    fun refreshPinnedShortcuts(context: Context) {
        try {
            val shortcutManager =
                context.getSystemService(ShortcutManager::class.java) ?: return
            val updates = ArrayList<ShortcutInfo>()
            for (pinned in shortcutManager.pinnedShortcuts) {
                val intent = pinned.intent ?: continue
                val packageName = intent.getStringExtra("pkg") ?: continue
                if (!intent.hasExtra("userId")) continue
                val userID = intent.getIntExtra("userId", 0)
                val icon = try {
                    context.packageManager.getApplicationIcon(packageName)
                } catch (e: Exception) {
                    Log.w(TAG, "refresh shortcut: no host icon for $packageName", e)
                    continue
                }
                val label = CloneDisplayName.get(context, userID, packageName)
                    ?: pinned.shortLabel?.toString()
                    ?: continue
                updates.add(
                    buildShortcut(
                        context, userID, packageName, label,
                        renderIcon(context, userID, packageName, icon)
                    )
                )
            }
            if (updates.isNotEmpty()) {
                val updated = shortcutManager.updateShortcuts(updates)
                Log.d(TAG, "refreshPinnedShortcuts(${updates.size}) -> $updated")
            }
        } catch (e: Exception) {
            Log.e(TAG, "refreshPinnedShortcuts failed", e)
        }
    }

    private fun requestPin(context: Context, userID: Int, info: AppInfo, label: String) {
        val launchIntent = launchIntent(context, userID, info.packageName)
        val iconBitmap = renderIcon(context, userID, info.packageName, info.icon)

        val shortcutManager = context.getSystemService(ShortcutManager::class.java)
        val shortcutId = info.packageName + "_" + userID
        var requested = false
        try {
            if (shortcutManager != null && shortcutManager.isRequestPinShortcutSupported) {
                val shortcut = buildShortcut(
                    context, userID, info.packageName, label, iconBitmap
                )
                // Already on the desktop: update it in place so a
                // re-create actually refreshes name + badged icon
                // instead of leaving the old pinned copy untouched.
                val alreadyPinned = try {
                    shortcutManager.pinnedShortcuts.any { it.id == shortcutId }
                } catch (e: Exception) {
                    Log.e(TAG, "pinnedShortcuts query failed", e)
                    false
                }
                if (alreadyPinned &&
                    shortcutManager.updateShortcuts(listOf(shortcut))
                ) {
                    toast(R.string.shortcut_created)
                    return
                }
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

    /**
     * Render any icon drawable (incl. adaptive icons) to a fixed-size
     * bitmap: the clone app's own icon with the CloneSpace badge in the
     * bottom-right corner, so the desktop shortcut is distinguishable
     * from the original app.
     */
    private fun renderIcon(
        context: Context,
        userID: Int,
        packageName: String,
        icon: Drawable?
    ): Bitmap {
        val hasCustomBadge = CloneCustomization.getBadgeText(context, userID, packageName).isNotEmpty()
        val hasCustomIcon = CloneCustomization.hasCustomIcon(context, userID, packageName)

        // The desktop icon is the clone app's own icon, never the host's.
        // The home grid may hand us a null icon (memory pressure skips
        // icon loading); reload the original from the package manager
        // before even considering the host fallback.
        var fromClone = icon != null || hasCustomIcon
        val baseDrawable = icon ?: try {
            context.packageManager.getApplicationIcon(packageName)
                .also { fromClone = true }
        } catch (e: Exception) {
            Log.w(TAG, "no host icon for $packageName, using host fallback", e)
            try {
                context.packageManager.getApplicationIcon(context.packageName)
            } catch (e2: Exception) {
                null
            }
        }
        val drawable = if (hasCustomIcon || hasCustomBadge) {
            CloneCustomization.resolveIcon(context, userID, packageName, baseDrawable) ?: baseDrawable
        } else {
            baseDrawable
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
        // Keep the user's custom corner badge clean; otherwise add the CloneSpace badge.
        return if (fromClone && !hasCustomBadge) CloneIconBadge.withBadge(context, bitmap) else bitmap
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
