package com.onebitmonochrome.blacksbbox.util

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager

/**
 * Ported from Silo launcher icon switcher.
 * Toggles activity-alias launcher entries cleanly while keeping at least one enabled.
 */
object LauncherIconManager {
    const val STYLE_CLASSIC = "classic"
    const val STYLE_BETA = "beta"

    private const val PREFS = "swiftspace_launcher_icon"
    private const val KEY_STYLE = "selected_style"

    private const val ALIAS_CLASSIC = "com.onebitmonochrome.blacksbbox.WelcomeAliasDefault"
    private const val ALIAS_BETA = "com.onebitmonochrome.blacksbbox.WelcomeAliasBeta"

    data class IconOption(val id: String, val aliasClass: String)

    val options = listOf(
        IconOption(STYLE_CLASSIC, ALIAS_CLASSIC),
        IconOption(STYLE_BETA, ALIAS_BETA)
    )

    fun currentStyle(context: Context): String {
        val saved = context.applicationContext
            .getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(KEY_STYLE, STYLE_CLASSIC)
        return if (options.any { it.id == saved }) saved ?: STYLE_CLASSIC else STYLE_CLASSIC
    }

    fun apply(context: Context, styleId: String): Boolean {
        val target = options.firstOrNull { it.id == styleId } ?: return false
        val pm = context.applicationContext.packageManager
        val pkg = context.applicationContext.packageName
        return runCatching {
            // Enable the target alias first so launcher always has an active entry
            pm.setComponentEnabledSetting(
                ComponentName(pkg, target.aliasClass),
                PackageManager.COMPONENT_ENABLED_STATE_ENABLED,
                PackageManager.DONT_KILL_APP
            )
            for (opt in options) {
                if (opt.aliasClass != target.aliasClass) {
                    pm.setComponentEnabledSetting(
                        ComponentName(pkg, opt.aliasClass),
                        PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
                        PackageManager.DONT_KILL_APP
                    )
                }
            }
            context.applicationContext
                .getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .edit()
                .putString(KEY_STYLE, target.id)
                .apply()
            true
        }.getOrDefault(false)
    }
}
