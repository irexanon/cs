package com.onebitmonochrome.blacksbbox.util

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import java.util.zip.ZipFile

/**
 * Ported from AppTwin's CompatibilityAssessment.
 * Evaluates installed host apps before cloning to warn about split APKs, ABI mismatch,
 * missing launcher entries, or unreadable base APKs.
 */
object CompatibilityInspector {

    enum class Level(val label: String) {
        VERIFIED("Ready"),
        SPLIT("Split APK"),
        PARTIAL("Check ABI"),
        WARNING("Warning")
    }

    data class Report(val level: Level, val detail: String)

    private val cache = ConcurrentHashMap<String, Report>()

    fun inspect(context: Context, packageName: String): Report {
        cache[packageName]?.let { return it }
        val report = compute(context, packageName)
        cache[packageName] = report
        return report
    }

    private fun compute(context: Context, packageName: String): Report {
        val pm = context.packageManager
        val appInfo = runCatching { pm.getApplicationInfo(packageName, 0) }.getOrNull()
            ?: return Report(Level.WARNING, "Source missing")

        val sourcePath = appInfo.sourceDir
        if (sourcePath.isNullOrBlank() || !File(sourcePath).canRead()) {
            return Report(Level.WARNING, "Base APK unreadable")
        }

        val hasLauncher = pm.getLaunchIntentForPackage(packageName) != null
        if (!hasLauncher) {
            return Report(Level.PARTIAL, "No launcher activity")
        }

        val splitDirs = appInfo.splitSourceDirs
        val hasSplits = !splitDirs.isNullOrEmpty()
        if (hasSplits) {
            val unreadableSplit = splitDirs!!.any { !File(it).canRead() }
            if (unreadableSplit) {
                return Report(Level.WARNING, "Split APK incomplete")
            }
        }

        // Quick native ABI check from APK lib/ entries (no heavy parsing)
        val supportedAbis = Build.SUPPORTED_ABIS.toSet()
        val abiWarning = runCatching {
            ZipFile(sourcePath).use { zip ->
                val abisInApk = HashSet<String>()
                val entries = zip.entries()
                while (entries.hasMoreElements()) {
                    val name = entries.nextElement().name
                    if (name.startsWith("lib/") && name.endsWith(".so")) {
                        val parts = name.split('/')
                        if (parts.size >= 3) abisInApk += parts[1]
                    }
                }
                abisInApk.isNotEmpty() && abisInApk.none { it in supportedAbis }
            }
        }.getOrDefault(false)

        if (abiWarning) {
            return Report(Level.PARTIAL, "ABI may need translation")
        }
        return if (hasSplits) {
            Report(Level.SPLIT, "${splitDirs!!.size + 1} APKs ready")
        } else {
            Report(Level.VERIFIED, "Fully compatible")
        }
    }
}
