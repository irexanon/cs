package com.aiyakuaile.clonespace.util.independent

import android.content.Context
import android.content.pm.PackageManager
import android.util.Log
import com.aiyakuaile.clonespace.engine.utils.compat.CloneDisplayName
import java.security.MessageDigest

/**
 * Registry of "independent" copies: real, separately installed shell
 * clones (engine runtime) installed under CloneSpace-owned package
 * names (see [IndependentInstaller]). One space may hold several
 * instances of the same original app; each instance is its own package
 * (own uid, own data), numbered from 1.
 *
 * Instance 1 keeps the original deterministic name
 * (`...ind.s<userId>.<orig>`) and record key (`v1|<userId>|<orig>`) so
 * copies installed before multi-instance support keep working as-is.
 * Instance n >= 2 inserts the number (`...ind.s<userId>.i<n>.<orig>`,
 * key `v1|<userId>|<orig>|i<n>`).
 *
 * The mapping itself is deterministic ([independentPackageName]); this
 * store only remembers which instances exist and at which versionCode,
 * so the UI can list/badge them without scanning every installed
 * package.
 *
 * A shell can also be uninstalled from the desktop / system settings,
 * behind the host's back. Listing therefore reconciles records against
 * PackageManager first ([pruneUninstalled]): a record whose shell
 * package is gone is dropped together with its custom name, so the
 * home card, space counts and name-uniqueness checks never keep
 * showing a copy that no longer exists. The home grid and counts
 * refresh on host start / return to foreground, which is when the
 * reconciliation runs.
 */
object IndependentStore {

    private const val TAG = "IndependentStore"
    private const val PREFS = "independent_packages"
    private const val KEY_PREFIX = "v1|"

    /** Package-name prefix owned by CloneSpace for independent copies. */
    const val PACKAGE_PREFIX = "com.aiyakuaile.clonespace.ind"

    /** One independent copy: instance [instance] of [orig] in [userId]. */
    data class Instance(val userId: Int, val orig: String, val instance: Int) {
        /** System package name of this copy's shell. */
        val packageName: String
            get() = independentPackageName(userId, orig, instance)
    }

    /**
     * Deterministic package name of instance [instance] of [orig] inside
     * space [userId], e.g. `com.aiyakuaile.clonespace.ind.s0.com.tencent.mm`
     * for instance 1 and `...ind.s0.i2.com.tencent.mm` for instance 2.
     *
     * Very long original names fall back to a hash form
     * (`...ind.s<userId>[.i<n>].h<sha256-prefix>`) so the result always
     * stays well inside Android's package-name length limits; the store
     * mapping keeps the reverse lookup, so reversibility of the name
     * itself is not needed.
     */
    fun independentPackageName(userId: Int, orig: String, instance: Int = 1): String {
        require(userId >= 0) { "userId must be >= 0, was $userId" }
        require(instance >= 1) { "instance must be >= 1, was $instance" }
        require(orig.isNotBlank() && orig.none { it.isWhitespace() }) {
            "invalid package name: '$orig'"
        }
        val scope = if (instance == 1) {
            "$PACKAGE_PREFIX.s$userId"
        } else {
            "$PACKAGE_PREFIX.s$userId.i$instance"
        }
        val full = "$scope.$orig"
        if (full.length <= MAX_PACKAGE_NAME_LENGTH) return full
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(orig.toByteArray(Charsets.UTF_8))
        val hex = digest.take(16).joinToString("") { "%02x".format(it) }
        return "$scope.h$hex"
    }

    /** True if [packageName] looks like one of our independent copies. */
    fun isIndependentPackageName(packageName: String): Boolean =
        packageName.startsWith("$PACKAGE_PREFIX.s")

    /**
     * True when at least one independent instance of [orig] exists for
     * space [userId] and is actually present on the device. A record
     * whose package was uninstalled behind our back does not count and
     * is pruned by the listing below.
     * Conversely, an installed instance-1 copy whose record was lost
     * (e.g. process death between the system installer's success and
     * [record]) self-heals: the record is rewritten from the installed
     * package. Higher instances cannot be probed without a record —
     * their number is unknowable — but [allocateInstance] still refuses
     * to reuse a package name that is installed, so an orphaned shell
     * is never silently overwritten.
     */
    fun isIndependent(ctx: Context, userId: Int, orig: String): Boolean {
        val recorded = listInstances(ctx, userId).filter { it.orig == orig }
        var healed = false
        if (recorded.none { it.instance == 1 }) {
            val firstPackage = independentPackageName(userId, orig, 1)
            val installedVersion = installedVersionCode(ctx, firstPackage)
            if (installedVersion != null) {
                Log.i(TAG, "self-healing missing record for $firstPackage")
                record(ctx, userId, orig, 1, installedVersion)
                healed = true
            }
        }
        return healed ||
            recorded.any { installedVersionCode(ctx, it.packageName) != null }
    }

    /**
     * Smallest instance number free for a new copy of [orig] in
     * [userId]. A number is taken when a present instance holds it,
     * when the candidate package is installed without a record
     * (orphaned shell: reinstalling over it would adopt its data), or
     * when the candidate package name collides with another recorded
     * instance's name (possible when an original package itself starts
     * with an `i<n>.`/`h<hex>` segment). An instance whose shell was
     * uninstalled behind our back is pruned by the listing below and
     * frees its number: the system cleared its data on uninstall, so
     * reuse cannot mix data.
     */
    fun allocateInstance(ctx: Context, userId: Int, orig: String): Int {
        val all = listAllInstances(ctx)
        val takenNumbers = all
            .filter { it.userId == userId && it.orig == orig }
            .map { it.instance }
            .toSet()
        val takenPackages = all.map { it.packageName }.toSet()
        var candidate = 1
        while (true) {
            if (candidate !in takenNumbers) {
                val packageName = independentPackageName(userId, orig, candidate)
                if (packageName !in takenPackages &&
                    installedVersionCode(ctx, packageName) == null
                ) {
                    return candidate
                }
            }
            candidate++
        }
    }

    /** Remember instance [instance] of [orig] installed in [userId]. */
    fun record(
        ctx: Context, userId: Int, orig: String, instance: Int, versionCode: Long
    ) {
        prefs(ctx).edit().putLong(key(userId, orig, instance), versionCode).apply()
    }

    /** Forget one instance (does not uninstall its package). */
    fun remove(ctx: Context, userId: Int, orig: String, instance: Int) {
        prefs(ctx).edit().remove(key(userId, orig, instance)).apply()
    }

    /**
     * Drop records whose shell package is no longer installed (the
     * user uninstalled the desktop shell outside the host), together
     * with their custom names, and return the pruned instances. Only
     * a definitive PackageManager "not found" prunes: any other
     * lookup failure propagates, so a transient error can never
     * delete a live copy's card. A disabled-but-installed shell still
     * resolves and keeps its card.
     */
    fun pruneUninstalled(ctx: Context): List<Instance> = reconcile(ctx).second

    /**
     * Every instance in space [userId] whose shell is still installed,
     * by original then number. Stale records are pruned first (see
     * [pruneUninstalled]), so callers listing cards/counts on host
     * start or home refresh never see an uninstalled shell.
     */
    fun listInstances(ctx: Context, userId: Int): List<Instance> =
        listAllInstances(ctx).filter { it.userId == userId }

    /** Every still-installed instance across all spaces (prunes stale). */
    fun listAllInstances(ctx: Context): List<Instance> = reconcile(ctx).first

    /** Split records into (still installed, pruned as uninstalled). */
    private fun reconcile(ctx: Context): Pair<List<Instance>, List<Instance>> {
        val recorded = recordedInstances(ctx)
        if (recorded.isEmpty()) return emptyList<Instance>() to emptyList()
        val (present, missing) = recorded.partition {
            installedVersionCode(ctx, it.packageName) != null
        }
        if (missing.isNotEmpty()) {
            val editor = prefs(ctx).edit()
            for (instance in missing) {
                editor.remove(key(instance.userId, instance.orig, instance.instance))
            }
            editor.apply()
            for (instance in missing) {
                Log.i(TAG, "pruning uninstalled shell ${instance.packageName}")
                try {
                    CloneDisplayName.clear(
                        ctx, instance.userId, instance.orig, instance.instance
                    )
                } catch (e: Exception) {
                    Log.w(TAG, "clearing pruned name failed: ${e.message}")
                }
            }
        }
        return present to missing
    }

    /** Raw records, without checking the shells still exist. */
    private fun recordedInstances(ctx: Context): List<Instance> =
        prefs(ctx).all.keys.mapNotNull { parseKey(it) }
            .sortedWith(compareBy({ it.userId }, { it.orig }, { it.instance }))

    /**
     * Shell version comparison: [originalVersionCode] is the current host
     * (engine) version, [independentVersionCode] the installed shell's.
     * [hasUpdate] when the host engine moved ahead of the shell.
     * Original-app updates need no regeneration; the shell reinstalls
     * the newer original inside itself on next launch.
     */
    data class UpdateInfo(
        val originalVersionCode: Long?,
        val originalVersionName: String?,
        val independentVersionCode: Long,
        val independentVersionName: String?
    ) {
        val hasUpdate: Boolean
            get() = originalVersionCode != null &&
                originalVersionCode > independentVersionCode
    }

    /** Update state of one instance's shell, or null if not installed. */
    fun updateInfo(
        ctx: Context, userId: Int, orig: String, instance: Int
    ): UpdateInfo? {
        val pm = ctx.packageManager
        val independentInfo = try {
            pm.getPackageInfo(independentPackageName(userId, orig, instance), 0)
        } catch (e: PackageManager.NameNotFoundException) {
            return null
        }
        val originalInfo = try {
            pm.getPackageInfo(ctx.packageName, 0)
        } catch (e: PackageManager.NameNotFoundException) {
            null
        }
        @Suppress("DEPRECATION")
        return UpdateInfo(
            originalVersionCode = originalInfo?.longVersionCode,
            originalVersionName = originalInfo?.versionName,
            independentVersionCode = independentInfo.longVersionCode,
            independentVersionName = independentInfo.versionName
        )
    }

    /** Signing certificate (DER) of an installed package, or null. */
    fun installedSigningCertificate(ctx: Context, packageName: String): ByteArray? =
        try {
            ctx.packageManager.getPackageInfo(
                packageName, PackageManager.GET_SIGNING_CERTIFICATES
            ).signingInfo?.apkContentsSigners?.firstOrNull()?.toByteArray()
        } catch (e: PackageManager.NameNotFoundException) {
            null
        }

    /** Recorded versionCode of one instance, or null if unrecorded. */
    fun recordedVersionCode(
        ctx: Context, userId: Int, orig: String, instance: Int
    ): Long? {
        val prefs = prefs(ctx)
        val key = key(userId, orig, instance)
        return if (prefs.contains(key)) prefs.getLong(key, -1L) else null
    }

    private fun installedVersionCode(ctx: Context, packageName: String): Long? =
        try {
            @Suppress("DEPRECATION")
            ctx.packageManager.getPackageInfo(packageName, 0).longVersionCode
        } catch (e: PackageManager.NameNotFoundException) {
            null
        }

    private fun key(userId: Int, orig: String, instance: Int): String =
        if (instance == 1) {
            "$KEY_PREFIX$userId|$orig"
        } else {
            "$KEY_PREFIX$userId|$orig|i$instance"
        }

    private fun parseKey(key: String): Instance? {
        if (!key.startsWith(KEY_PREFIX)) return null
        val parts = key.removePrefix(KEY_PREFIX).split('|')
        val userId = parts.getOrNull(0)?.toIntOrNull() ?: return null
        val orig = parts.getOrNull(1)?.takeIf { it.isNotBlank() } ?: return null
        val instance = when (parts.size) {
            2 -> 1
            3 -> parts[2].removePrefix("i").toIntOrNull()
                ?.takeIf { parts[2].startsWith("i") && it >= 2 }
                ?: return null
            else -> return null
        }
        return Instance(userId, orig, instance)
    }

    private fun prefs(ctx: Context) =
        ctx.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    // Hard cap from resources.arsc: its table package-name field is a fixed
    // 128-char array (127 usable), so a longer name cannot be patched in
    // and Resources lookups would keep seeing the original package. Names
    // past the cap take the hash form instead of silently skipping the patch.
    private const val MAX_PACKAGE_NAME_LENGTH = 127
}
