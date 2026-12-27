package com.onebitmonochrome.blacksbbox.util

import android.Manifest
import android.annotation.SuppressLint
import android.app.AlarmManager
import android.app.AppOpsManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.content.pm.PermissionInfo
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.Process
import android.provider.Settings
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.onebitmonochrome.blacksbbox.data.CloneStore
import top.niunaijun.blackbox.BlackBoxCore

/**
 * Ported from AppTwin's ClonePermissionPolicy & AndroidClonePermissionOperations.
 * Scans declared permissions across all cloned apps, classifies them into actionable
 * runtime/special permissions, automatically granted permissions, and unsupported
 * host-missing permissions, and resolves exact Android settings intents.
 */
object ClonePermissionManager {

    enum class Category {
        RUNTIME,
        SPECIAL,
        AUTOMATIC,
        UNSUPPORTED
    }

    enum class Action {
        REQUEST_RUNTIME,
        OPEN_APP_DETAILS,
        OPEN_SPECIAL_SETTINGS,
        NONE
    }

    enum class VirtualScope {
        SPACE_SCOPED,
        HOST_SHARED,
        NOT_SUPPORTED
    }

    data class CloneTarget(
        val groupId: Long,
        val groupName: String,
        val userId: Int,
        val packageName: String,
        val appLabel: String
    )

    data class PermissionSummary(
        val permission: String,
        val label: String,
        val category: Category,
        val virtualScope: VirtualScope,
        val granted: Boolean,
        val action: Action,
        val affectedClones: List<CloneTarget>
    ) {
        val actionRequired: Boolean get() = action != Action.NONE
    }

    data class ScanSnapshot(
        val summaries: List<PermissionSummary>,
        val cloneCount: Int
    ) {
        val actionable: List<PermissionSummary> get() = summaries.filter { it.category == Category.RUNTIME || it.category == Category.SPECIAL }
        val actionRequired: List<PermissionSummary> get() = summaries.filter { it.actionRequired }
        val readyCount: Int get() = actionable.count { it.granted }
        val totalActionable: Int get() = actionable.size
        val automatic: List<PermissionSummary> get() = summaries.filter { it.category == Category.AUTOMATIC }
        val unsupported: List<PermissionSummary> get() = summaries.filter { it.category == Category.UNSUPPORTED }
    }

    data class SettingsDestination(val action: String, val packageScoped: Boolean = true)

    @SuppressLint("InlinedApi")
    private val SPECIAL_PERMISSIONS = setOf(
        Manifest.permission.MANAGE_EXTERNAL_STORAGE,
        Manifest.permission.SYSTEM_ALERT_WINDOW,
        Manifest.permission.WRITE_SETTINGS,
        Manifest.permission.REQUEST_INSTALL_PACKAGES,
        Manifest.permission.SCHEDULE_EXACT_ALARM,
        Manifest.permission.USE_EXACT_ALARM,
        Manifest.permission.PACKAGE_USAGE_STATS
    )

    @SuppressLint("InlinedApi")
    private val SUPPORTED_RUNTIME_PERMISSIONS = setOf(
        Manifest.permission.CAMERA,
        Manifest.permission.RECORD_AUDIO,
        Manifest.permission.ACCESS_FINE_LOCATION,
        Manifest.permission.ACCESS_COARSE_LOCATION,
        Manifest.permission.ACCESS_BACKGROUND_LOCATION,
        Manifest.permission.READ_CONTACTS,
        Manifest.permission.WRITE_CONTACTS,
        Manifest.permission.READ_EXTERNAL_STORAGE,
        Manifest.permission.WRITE_EXTERNAL_STORAGE,
        "android.permission.READ_MEDIA_IMAGES",
        "android.permission.READ_MEDIA_VIDEO",
        "android.permission.POST_NOTIFICATIONS"
    )

    fun scan(context: Context): ScanSnapshot {
        val appCtx = context.applicationContext
        val pm = appCtx.packageManager
        val hostPermissions = hostRequestedPermissions(appCtx, pm)
        val requirements = ArrayList<Requirement>()
        var cloneCount = 0

        val groups = CloneStore.groups()
        for (group in groups) {
            val clones = CloneStore.groupClones(group.id)
                .filterNot { CloneStore.isHelper(it.packageName) }
            for (clone in clones) {
                cloneCount++
                val pkgInfo = runCatching {
                    BlackBoxCore.getBPackageManager().getPackageInfo(
                        clone.packageName,
                        PackageManager.GET_PERMISSIONS,
                        clone.userId
                    )
                }.getOrNull() ?: sourcePackageInfo(pm, clone.packageName) ?: continue

                val label = clone.label?.takeIf { it.isNotBlank() }
                    ?: runCatching {
                        pkgInfo.applicationInfo?.loadLabel(pm)?.toString()
                    }.getOrNull()?.takeIf { it.isNotBlank() }
                    ?: clone.packageName

                val target = CloneTarget(
                    groupId = group.id,
                    groupName = group.name,
                    userId = clone.userId,
                    packageName = clone.packageName,
                    appLabel = label
                )

                pkgInfo.requestedPermissions.orEmpty().distinct().forEach { perm ->
                    requirements += buildRequirement(appCtx, pm, perm, target, hostPermissions)
                }
            }
        }

        val summaries = requirements
            .groupBy { it.permission }
            .map { (perm, list) ->
                val first = list.first()
                val granted = when (first.category) {
                    Category.AUTOMATIC -> true
                    Category.UNSUPPORTED -> false
                    Category.RUNTIME, Category.SPECIAL -> list.all { it.granted }
                }
                val action = when {
                    granted -> Action.NONE
                    first.category == Category.RUNTIME && list.any { it.canRequestRuntime } -> Action.REQUEST_RUNTIME
                    first.category == Category.RUNTIME -> Action.OPEN_APP_DETAILS
                    first.category == Category.SPECIAL -> Action.OPEN_SPECIAL_SETTINGS
                    else -> Action.NONE
                }
                PermissionSummary(
                    permission = perm,
                    label = first.label,
                    category = first.category,
                    virtualScope = first.virtualScope,
                    granted = granted,
                    action = action,
                    affectedClones = list.map { it.target }.distinctBy { "${it.userId}:${it.packageName}" }
                )
            }
            .sortedWith(
                compareByDescending<PermissionSummary> { it.actionRequired }
                    .thenBy { it.category.ordinal }
                    .thenBy { it.label.lowercase() }
            )

        return ScanSnapshot(summaries = summaries, cloneCount = cloneCount)
    }

    private data class Requirement(
        val permission: String,
        val label: String,
        val category: Category,
        val virtualScope: VirtualScope,
        val granted: Boolean,
        val canRequestRuntime: Boolean,
        val target: CloneTarget
    )

    private fun buildRequirement(
        context: Context,
        pm: PackageManager,
        permission: String,
        target: CloneTarget,
        hostPermissions: Set<String>
    ): Requirement {
        val hostDeclared = permission in hostPermissions
        val hostGranted = ContextCompat.checkSelfPermission(context, permission) ==
            PackageManager.PERMISSION_GRANTED
        val permInfo = runCatching { pm.getPermissionInfo(permission, 0) }.getOrNull()
        val label = permInfo?.loadLabel(pm)?.toString()
            ?.takeIf { it.isNotBlank() && !it.startsWith("android.permission.") }
            ?.replaceFirstChar { it.uppercase() }
            ?: permission.substringAfterLast('.').lowercase().replace('_', ' ')
                .replaceFirstChar { it.uppercase() }

        val special = permission in SPECIAL_PERMISSIONS
        val baseProtection = permInfo?.protectionLevel?.and(PermissionInfo.PROTECTION_MASK_BASE)

        val category = when {
            !hostDeclared && !hostGranted && !special -> Category.UNSUPPORTED
            special -> if (hostDeclared || isSpecialSupported(permission)) Category.SPECIAL else Category.UNSUPPORTED
            baseProtection == PermissionInfo.PROTECTION_DANGEROUS -> Category.RUNTIME
            baseProtection == PermissionInfo.PROTECTION_NORMAL -> Category.AUTOMATIC
            hostGranted -> Category.AUTOMATIC
            else -> Category.UNSUPPORTED
        }

        val granted = when (category) {
            Category.SPECIAL -> isSpecialGranted(context, permission)
            Category.AUTOMATIC -> true
            Category.RUNTIME -> hostGranted
            Category.UNSUPPORTED -> false
        }

        val scope = when {
            category == Category.UNSUPPORTED -> VirtualScope.NOT_SUPPORTED
            permission in SUPPORTED_RUNTIME_PERMISSIONS -> VirtualScope.SPACE_SCOPED
            else -> VirtualScope.HOST_SHARED
        }

        val canRequest = category == Category.RUNTIME && hostDeclared &&
            !(permission == Manifest.permission.ACCESS_BACKGROUND_LOCATION &&
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.R)

        return Requirement(permission, label, category, scope, granted, canRequest, target)
    }

    private fun isSpecialSupported(permission: String): Boolean {
        return permission == Manifest.permission.MANAGE_EXTERNAL_STORAGE ||
            permission == Manifest.permission.SYSTEM_ALERT_WINDOW ||
            permission == Manifest.permission.WRITE_SETTINGS ||
            permission == Manifest.permission.REQUEST_INSTALL_PACKAGES ||
            permission == Manifest.permission.SCHEDULE_EXACT_ALARM ||
            permission == Manifest.permission.USE_EXACT_ALARM ||
            permission == Manifest.permission.PACKAGE_USAGE_STATS
    }

    @SuppressLint("InlinedApi")
    fun isSpecialGranted(context: Context, permission: String): Boolean = when (permission) {
        Manifest.permission.MANAGE_EXTERNAL_STORAGE ->
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && Environment.isExternalStorageManager()
        Manifest.permission.SYSTEM_ALERT_WINDOW -> Settings.canDrawOverlays(context)
        Manifest.permission.WRITE_SETTINGS -> Settings.System.canWrite(context)
        Manifest.permission.REQUEST_INSTALL_PACKAGES ->
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) context.packageManager.canRequestPackageInstalls() else true
        Manifest.permission.SCHEDULE_EXACT_ALARM,
        Manifest.permission.USE_EXACT_ALARM ->
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                context.getSystemService(AlarmManager::class.java)?.canScheduleExactAlarms() == true
            } else true
        Manifest.permission.PACKAGE_USAGE_STATS -> runCatching {
            val appOps = context.getSystemService(AppOpsManager::class.java) ?: return@runCatching false
            val mode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                appOps.unsafeCheckOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), context.packageName)
            } else {
                @Suppress("DEPRECATION")
                appOps.checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), context.packageName)
            }
            mode == AppOpsManager.MODE_ALLOWED
        }.getOrDefault(false)
        else -> false
    }

    fun isAllFilesGranted(): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.R || Environment.isExternalStorageManager()

    fun areNotificationsEnabled(context: Context): Boolean =
        NotificationManagerCompat.from(context).areNotificationsEnabled()

    @SuppressLint("InlinedApi")
    fun settingsDestination(permission: String): SettingsDestination = when (permission) {
        Manifest.permission.MANAGE_EXTERNAL_STORAGE ->
            SettingsDestination(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION)
        Manifest.permission.SYSTEM_ALERT_WINDOW ->
            SettingsDestination(Settings.ACTION_MANAGE_OVERLAY_PERMISSION)
        Manifest.permission.WRITE_SETTINGS ->
            SettingsDestination(Settings.ACTION_MANAGE_WRITE_SETTINGS)
        Manifest.permission.REQUEST_INSTALL_PACKAGES ->
            SettingsDestination(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES)
        Manifest.permission.SCHEDULE_EXACT_ALARM,
        Manifest.permission.USE_EXACT_ALARM ->
            SettingsDestination(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM)
        Manifest.permission.PACKAGE_USAGE_STATS ->
            SettingsDestination(Settings.ACTION_USAGE_ACCESS_SETTINGS, packageScoped = false)
        else -> SettingsDestination(Settings.ACTION_APPLICATION_DETAILS_SETTINGS)
    }

    fun openPermissionSettings(context: Context, permission: String) {
        val dest = settingsDestination(permission)
        val intent = Intent(dest.action).apply {
            if (dest.packageScoped) {
                data = Uri.fromParts("package", context.packageName, null)
            }
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val fallback = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
            data = Uri.fromParts("package", context.packageName, null)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { context.startActivity(intent) }
            .onFailure { runCatching { context.startActivity(fallback) } }
    }

    fun openAppDetails(context: Context) {
        val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
            data = Uri.fromParts("package", context.packageName, null)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { context.startActivity(intent) }
    }

    fun openNotificationSettings(context: Context) {
        val intent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
                putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        } else {
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                data = Uri.fromParts("package", context.packageName, null)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        }
        runCatching { context.startActivity(intent) }
            .onFailure { openAppDetails(context) }
    }

    private fun hostRequestedPermissions(context: Context, pm: PackageManager): Set<String> = runCatching {
        val info = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.getPackageInfo(context.packageName, PackageManager.PackageInfoFlags.of(PackageManager.GET_PERMISSIONS.toLong()))
        } else {
            @Suppress("DEPRECATION")
            pm.getPackageInfo(context.packageName, PackageManager.GET_PERMISSIONS)
        }
        info.requestedPermissions.orEmpty().toSet()
    }.getOrDefault(emptySet())

    private fun sourcePackageInfo(pm: PackageManager, packageName: String): PackageInfo? = runCatching {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.getPackageInfo(packageName, PackageManager.PackageInfoFlags.of(PackageManager.GET_PERMISSIONS.toLong()))
        } else {
            @Suppress("DEPRECATION")
            pm.getPackageInfo(packageName, PackageManager.GET_PERMISSIONS)
        }
    }.getOrNull()
}
