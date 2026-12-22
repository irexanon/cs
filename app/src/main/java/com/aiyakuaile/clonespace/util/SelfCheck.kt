package com.aiyakuaile.clonespace.util

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import com.aiyakuaile.clonespace.engine.CloneSpaceCore
import com.aiyakuaile.clonespace.engine.core.GmsCore
import com.aiyakuaile.clonespace.engine.core.env.BEnvironment
import com.aiyakuaile.clonespace.engine.core.log.CloneLog
import com.aiyakuaile.clonespace.view.log.LogAnalyzer
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * One-shot in-app self-check: everything that previously took a
 * release-test-log round trip, checked in a single pass on the device
 * and rendered as a copyable/downloadable report.
 *
 * Covers host + in-space GMS package state (version, signatures,
 * enabled), CN/global feature markers, account authenticator and
 * content-provider resolution, chimera service resolution, and an
 * automatic FATAL classification of the newest log session of every
 * app in the space. Read-only: never installs, stops or mutates.
 */
object SelfCheck {

    private val CORE_PACKAGES = listOf(
        GmsCore.GMS_PKG, GmsCore.GSF_PKG, GmsCore.VENDING_PKG
    )
    private val OPTIONAL_PACKAGES = listOf(
        "com.google.android.gms.all_optional_modules",
        "com.google.android.gms.policy_sidecar_o",
        "com.google.android.instantapps.supervisor",
        "com.google.android.gsf.login",
        "com.google.android.backuptransport",
        "com.google.android.configupdater",
        "com.google.android.syncadapters.contacts",
        "com.google.android.syncadapters.calendar",
        "com.google.android.partnersetup",
        "com.google.android.setupwizard"
    )
    private val FEATURES = listOf(
        "cn.google",
        "cn.google.services",
        "com.google.android.feature.services_updater"
    )
    private val SERVICES = listOf(
        "com.google.android.gms" to
            "com.google.android.gms.chimera.PersistentApiService",
        "com.google.android.gms" to
            "com.google.android.gms.chimera.GmsApiService",
        "com.google.android.gms" to
            "com.google.android.gms.ads.identifier.service.AdvertisingIdService",
        "com.google.android.gms" to
            "com.google.android.gms.auth.account.authenticator.GoogleAccountAuthenticatorService"
    )
    private val PROVIDERS = listOf(
        "com.google.android.gms.phenotype",
        "com.google.android.gsf.gservices",
        "com.google.settings",
        "com.google.android.gms.auth.accounts",
        "com.google.android.gms.fonts"
    )

    /** Build the full report. Blocking; call off the UI thread. */
    fun run(context: Context, userId: Int): String {
        val out = StringBuilder()
        val pm = context.packageManager
        val core = CloneSpaceCore.get()
        val bpm = CloneSpaceCore.getBPackageManager()

        out.appendLine("CloneSpace self-check report")
        out.appendLine(
            "time: " + SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date())
        )
        out.appendLine("space: ${userId + 1} (userId=$userId)")
        out.appendLine("app version: ${UpdateChecker.currentVersion(context)}")
        out.appendLine(
            "device: ${Build.MANUFACTURER} ${Build.MODEL} / Android ${Build.VERSION.RELEASE}" +
                " (SDK ${Build.VERSION.SDK_INT})"
        )
        runCatching {
            val profile = core.getDeviceProfile(userId)
            out.appendLine(
                "device profile: ${profile.displayModel()} / Android ${profile.release}"
            )
        }
        out.appendLine()

        out.appendLine("== Host GMS ==")
        out.appendLine("isSupportGms: ${runCatching { core.isSupportGms }.getOrNull()}")
        for (pkg in CORE_PACKAGES + OPTIONAL_PACKAGES) {
            out.appendLine(hostPackageLine(pm, pkg))
        }
        out.appendLine()

        out.appendLine("== In-space GMS ==")
        out.appendLine("isInstallGms: ${runCatching { core.isInstallGms(userId) }.getOrNull()}")
        out.appendLine("gms version: ${runCatching { core.getGmsVersion(userId) }.getOrNull()}")
        for (pkg in CORE_PACKAGES) {
            out.appendLine(spacePackageLine(bpm, pkg, userId, core = true))
        }
        for (pkg in OPTIONAL_PACKAGES) {
            out.appendLine(spacePackageLine(bpm, pkg, userId, core = false))
        }
        out.appendLine()

        out.appendLine("== Feature markers (host) ==")
        for (feature in FEATURES) {
            val has = runCatching { pm.hasSystemFeature(feature) }.getOrNull()
            out.appendLine("$feature: $has")
        }
        out.appendLine(
            "note: in-space guests see cn markers hidden and " +
                "services_updater present when GMS is installed in the space"
        )
        out.appendLine()

        out.appendLine("== Account authenticator (in-space) ==")
        val authIntent = Intent("android.accounts.AccountAuthenticator")
            .setPackage(GmsCore.GMS_PKG)
        val authenticators = runCatching {
            bpm.queryIntentServices(authIntent, 0, userId)
        }.getOrNull().orEmpty()
        out.appendLine("authenticator services resolved: ${authenticators.size}")
        authenticators.forEach {
            out.appendLine("  ${it.serviceInfo?.packageName}/${it.serviceInfo?.name}")
        }
        out.appendLine()

        out.appendLine("== Content providers (in-space) ==")
        for (authority in PROVIDERS) {
            val info = runCatching {
                bpm.resolveContentProvider(authority, 0, userId)
            }.getOrNull()
            out.appendLine(
                "$authority: " + if (info == null) "NOT RESOLVED"
                else "${info.packageName}/${info.name} exported=${info.exported}"
            )
        }
        out.appendLine()

        out.appendLine("== Chimera services (in-space) ==")
        for ((pkg, cls) in SERVICES) {
            val info = runCatching {
                bpm.getServiceInfo(ComponentName(pkg, cls), 0, userId)
            }.getOrNull()
            out.appendLine(
                "$cls: " + if (info == null) "NOT RESOLVED"
                else "resolved exported=${info.exported} process=${info.processName}"
            )
        }
        out.appendLine()

        out.appendLine("== Chimera staging (in-space GMS) ==")
        // Module APKs are staged by GMS itself (extracted from
        // assets/chimera-modules, install-time/on-demand splits, or
        // downloaded after phenotype config fetch) into device-
        // protected app_chimera/m/<id>/*.apk. An empty/missing staging
        // dir + "Service without Chimera impl" means bootstrap never
        // completed; a populated dir means loading, not staging, fails.
        runCatching {
            val deDir = BEnvironment.getDeDataDir(GmsCore.GMS_PKG, userId)
            val dataDir = BEnvironment.getDataDir(GmsCore.GMS_PKG, userId)
            out.appendLine("deDir=$deDir exists=${deDir.isDirectory}")
            out.appendLine("dataDir=$dataDir exists=${dataDir.isDirectory}")
            val modulesDir = File(deDir, "app_chimera/m")
            val moduleApks = modulesDir.walkTopDown()
                .filter { it.isFile && it.name.endsWith(".apk") }
                .toList()
            out.appendLine(
                "app_chimera/m exists=${modulesDir.isDirectory} " +
                    "moduleApks=${moduleApks.size}"
            )
            moduleApks.take(20).forEach {
                out.appendLine("  module ${it.parentFile?.name}/${it.name} bytes=${it.length()}")
            }
            val binderBuffer = File(deDir, "files/binder_buffer_size.txt")
            out.appendLine("files/binder_buffer_size.txt exists=${binderBuffer.exists()}")
            val phenotypeDir = File(deDir, "files/phenotype")
            val phenotypeFiles = phenotypeDir.walkTopDown()
                .count { it.isFile }
            out.appendLine(
                "files/phenotype exists=${phenotypeDir.isDirectory} files=$phenotypeFiles"
            )
            val hostAi = runCatching {
                pm.getApplicationInfo(GmsCore.GMS_PKG, 0)
            }.getOrNull()
            out.appendLine(
                "host splits=${hostAi?.splitNames?.toList()} " +
                    "paths=${hostAi?.splitSourceDirs?.map { File(it).name }}"
            )
            val spaceAi = runCatching {
                bpm.getPackageInfo(GmsCore.GMS_PKG, 0, userId)?.applicationInfo
            }.getOrNull()
            out.appendLine(
                "space splits=${spaceAi?.splitNames?.toList()} " +
                    "paths=${spaceAi?.splitSourceDirs?.map {
                        File(it).name + "(exists=" + File(it).exists() + ")"
                    }}"
            )
            out.appendLine(
                "space ai.dataDir=${spaceAi?.dataDir} " +
                    "deviceProtectedDataDir=${spaceAi?.deviceProtectedDataDir}"
            )
        }.onFailure {
            out.appendLine("chimera staging check ERROR ${it.javaClass.simpleName}: ${it.message}")
        }
        out.appendLine()

        out.appendLine("== Recent log findings (newest session per app) ==")
        val spaceDir = CloneLog.getSpaceLogsDir(userId)
        val appDirs = spaceDir.listFiles { f -> f.isDirectory }
            ?.sortedBy { it.name }.orEmpty()
        if (appDirs.isEmpty()) {
            out.appendLine("no log sessions in this space")
        }
        for (dir in appDirs) {
            val pkg = dir.name
            val session = runCatching { CloneLog.listSessions(userId, pkg) }
                .getOrNull()?.firstOrNull() ?: continue
            val text = runCatching { CloneLog.readFile(session.file) }.getOrDefault("")
            // Sessions created before a host upgrade carry old findings;
            // flag them so stale crashes are not read as current failures.
            val sessionHost = Regex("(?m)^# host version: (.+)$")
                .find(text)?.groupValues?.get(1)?.trim()
            val currentHost = UpdateChecker.currentVersion(context)
            val staleNote = when {
                sessionHost == null ->
                    " (host version unknown, may predate current fixes)"
                sessionHost != currentHost ->
                    " (OLD host version $sessionHost, findings may predate current fixes)"
                else -> ""
            }
            out.appendLine("[$pkg] session ${session.fileName}$staleNote")
            out.appendLine(LogAnalyzer.summarizeText(text).prependIndent("  "))
        }
        out.appendLine()
        out.appendLine("== End ==")
        return out.toString()
    }

    private fun hostPackageLine(pm: PackageManager, pkg: String): String {
        return try {
            val pi = pm.getPackageInfo(pkg, PackageManager.GET_SIGNING_CERTIFICATES)
            val ai = pi.applicationInfo
            "$pkg: version=${pi.versionName} code=${pi.longVersionCode}" +
                " enabled=${ai?.enabled} sigs=${pi.signingInfo?.apkContentsSigners?.size ?: 0}"
        } catch (e: PackageManager.NameNotFoundException) {
            "$pkg: NOT PRESENT on host"
        } catch (t: Throwable) {
            "$pkg: ERROR ${t.javaClass.simpleName}: ${t.message}"
        }
    }

    private fun spacePackageLine(
        bpm: com.aiyakuaile.clonespace.engine.fake.frameworks.BPackageManager,
        pkg: String,
        userId: Int,
        core: Boolean
    ): String {
        val tag = if (core) "core" else "optional"
        return try {
            val pi = bpm.getPackageInfo(
                pkg,
                PackageManager.GET_SIGNING_CERTIFICATES or
                    PackageManager.GET_SIGNATURES,
                userId
            ) ?: return "$pkg [$tag]: NOT INSTALLED in space"
            val ai = pi.applicationInfo
            val sourceExists = ai?.sourceDir?.let { File(it).exists() } ?: false
            "$pkg [$tag]: version=${pi.versionName} code=${pi.longVersionCode}" +
                " enabled=${ai?.enabled} uid=${ai?.uid}" +
                " sigs=${pi.signatures?.size ?: 0}" +
                " signingInfo=${pi.signingInfo != null}" +
                " sourceDir=${ai?.sourceDir} exists=$sourceExists"
        } catch (t: Throwable) {
            "$pkg [$tag]: ERROR ${t.javaClass.simpleName}: ${t.message}"
        }
    }
}
