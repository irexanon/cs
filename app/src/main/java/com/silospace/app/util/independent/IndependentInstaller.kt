package com.silospace.app.util.independent

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageInstaller
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.util.Log
import com.silospace.app.app.AppManager
import com.silospace.engine.utils.CloneIconBadge
import com.silospace.engine.utils.compat.CloneDisplayName
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.security.MessageDigest
import java.util.UUID
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger

/**
 * Builds and installs a shell clone for one space (dual-mode design
 * section 10): take the embedded shell template APK (engine runtime,
 * a few MB), rewrite its package name / label / icon / shell config for
 * this clone, re-sign with the dedicated identity and hand it to the
 * system installer. Opening the installed shell virtual-runs the
 * original app inside itself under its own uid.
 *
 * The same pipeline serves first install and shell update (host engine
 * moved ahead): same package name and signature replace in place, clone
 * data preserved. Original-app updates need no regeneration; the shell
 * reinstalls the newer original inside itself on next launch.
 *
 * Installs are serialized on a single background thread (including waiting
 * for the user to confirm in the system installer UI, up to
 * [INSTALL_TIMEOUT_MINUTES] minutes). Only one install runs at a time:
 * [install] returns false while another is in flight, so a rotation (or a
 * second tap) cannot queue a duplicate whose name was allocated against
 * the same pre-install state. [onResult] is invoked exactly once on the
 * main thread, unless the user cancels waiting ([detachWaiting]) or a
 * recreated UI rebinds with [attach], which replaces the callbacks.
 */
object IndependentInstaller {

    private const val TAG = "IndependentInstaller"
    private const val INSTALL_TIMEOUT_MINUTES = 10L
    private const val ACTION_PREFIX =
        "com.silospace.app.action.INDEPENDENT_INSTALL."
    private const val SHELL_TEMPLATE_ASSET = "shell_template.bin"
    private const val SHELL_TEMPLATE_PACKAGE = "com.silospace.shell"
    private const val SHELL_CONFIG_ENTRY = "assets/shell_config.json"

    private val executor = Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, "independent-installer").apply { isDaemon = true }
    }
    private val mainHandler = Handler(Looper.getMainLooper())
    private val requestCodes = AtomicInteger(0)

    // UI binding for the one in-flight install. Guarded by [stateLock];
    // callbacks are grabbed at delivery time (main thread), so a UI
    // recreated by rotation can take over via [attach] and the stale
    // instance's callbacks never fire.
    private val stateLock = Any()
    private var running = false
    private var detached = false
    private var lastPercent = 0
    private var lastStage = Stage.PREPARE
    private var progressListener: ((Int, Stage) -> Unit)? = null
    private var resultListener: ((Boolean, String) -> Unit)? = null

    /** String resource for the success toast, set by the starting UI. */
    @Volatile
    var successMessageRes: Int? = null
        private set

    fun isRunning(): Boolean = synchronized(stateLock) { running }

    /**
     * Rebind a recreated UI (rotation) to the in-flight install and
     * replay the latest progress so its dialog reappears. Returns false
     * when nothing is running or the user already cancelled waiting.
     * Call on the main thread.
     */
    fun attach(
        onProgress: (Int, Stage) -> Unit,
        onResult: (Boolean, String) -> Unit
    ): Boolean {
        val replay = synchronized(stateLock) {
            if (!running || detached) return false
            progressListener = onProgress
            resultListener = onResult
            lastPercent to lastStage
        }
        try {
            onProgress(replay.first, replay.second)
        } catch (e: Exception) {
            Log.e(TAG, "onProgress replay threw", e)
        }
        return true
    }

    /**
     * User cancelled waiting for the system confirmation: drop the UI
     * callbacks so the dialog can close, but leave the install session
     * alone — if it completes in the background, the shell is recorded
     * and its card appears on the next host refresh/reconcile.
     */
    fun detachWaiting() {
        synchronized(stateLock) {
            if (running) {
                detached = true
                progressListener = null
                resultListener = null
            }
        }
    }

    /** Creation stages reported to the progress dialog, in order. */
    enum class Stage { PREPARE, GENERATE, PACKAGE, SIGN, INSTALL, WAIT }

    /**
     * [instance] null allocates the next free instance number (add flow:
     * every add is a new, isolated copy); a number regenerates that
     * instance in place (shell update, data preserved).
     */
    fun install(
        ctx: Context,
        userId: Int,
        origPackage: String,
        instance: Int? = null,
        label: String? = null,
        successMessageRes: Int? = null,
        onProgress: ((Int, Stage) -> Unit)? = null,
        onResult: (Boolean, String) -> Unit
    ): Boolean {
        synchronized(stateLock) {
            if (running) return false
            running = true
            detached = false
            lastPercent = 5
            lastStage = Stage.PREPARE
            progressListener = onProgress
            resultListener = onResult
            this.successMessageRes = successMessageRes
        }
        val appContext = ctx.applicationContext
        fun progress(percent: Int, stage: Stage) {
            synchronized(stateLock) {
                lastPercent = percent
                lastStage = stage
            }
            mainHandler.post {
                val listener = synchronized(stateLock) {
                    if (detached) null else progressListener
                } ?: return@post
                try {
                    listener(percent, stage)
                } catch (e: Exception) {
                    Log.e(TAG, "onProgress callback threw", e)
                }
            }
        }
        executor.execute {
            val (success, message) = try {
                installBlocking(
                    appContext, userId, origPackage, instance, label, ::progress
                )
            } catch (e: Exception) {
                Log.e(TAG, "independent install failed for $origPackage", e)
                false to "独立包安装失败：${e.message ?: e.javaClass.simpleName}"
            }
            mainHandler.post {
                val listener = synchronized(stateLock) {
                    running = false
                    val current = if (detached) null else resultListener
                    progressListener = null
                    resultListener = null
                    detached = false
                    current
                }
                try {
                    listener?.invoke(success, message)
                } catch (e: Exception) {
                    Log.e(TAG, "onResult callback threw", e)
                }
            }
        }
        return true
    }

    /** Runs on the installer thread; blocks until the system installer answers. */
    private fun installBlocking(
        ctx: Context,
        userId: Int,
        origPackage: String,
        requestedInstance: Int?,
        requestedLabel: String?,
        progress: (Int, Stage) -> Unit = { _, _ -> }
    ): Pair<Boolean, String> {
        progress(8, Stage.PREPARE)
        if (origPackage == ctx.packageName) {
            return false to "不能为 SiloSpace 本身生成独立包"
        }
        if (IndependentStore.isIndependentPackageName(origPackage)) {
            return false to "该应用已经是独立包"
        }
        // Allocation runs on this serialized thread, so two queued adds
        // of the same app cannot grab the same instance number.
        val instance = requestedInstance
            ?: IndependentStore.allocateInstance(ctx, userId, origPackage)
        val newPackage =
            IndependentStore.independentPackageName(userId, origPackage, instance)

        val pm = ctx.packageManager
        val origInfo = try {
            pm.getPackageInfo(origPackage, 0)
        } catch (e: PackageManager.NameNotFoundException) {
            return false to "原应用未安装：$origPackage"
        }
        val appInfo = origInfo.applicationInfo
            ?: return false to "无法读取原应用信息：$origPackage"
        // Clone name chosen at creation is the shell's desktop label;
        // shell updates (no label passed) reuse the stored name. Legacy
        // copies without one keep original label + 分身 (+ number).
        val storedLabel = CloneDisplayName.get(ctx, userId, origPackage, instance)
        val chosenLabel = requestedLabel?.trim()?.takeIf { it.isNotEmpty() }
            ?: storedLabel
        val label = chosenLabel
            ?: (pm.getApplicationLabel(appInfo).toString()
                .ifBlank { origPackage } + "分身" +
                if (instance >= 2) instance.toString() else "")

        // An existing shell signed by a different (lost) key can never be
        // updated in place; fail before generating anything.
        signatureConflict(ctx, newPackage)?.let { return false to it }
        val isUpdate = try {
            pm.getPackageInfo(newPackage, 0)
            true
        } catch (e: PackageManager.NameNotFoundException) {
            false
        }

        if (!pm.canRequestPackageInstalls()) {
            openInstallPermissionSettings(ctx)
            return false to "请先允许 SiloSpace 安装未知应用（已打开系统设置），然后重试"
        }

        progress(25, Stage.GENERATE)
        val workDir = File(ctx.cacheDir, "independent/$newPackage")
        workDir.deleteRecursively()
        workDir.mkdirs()
        try {
            val template = File(workDir, "shell_template.bin")
            ctx.assets.open(SHELL_TEMPLATE_ASSET).use { input ->
                template.outputStream().use { input.copyTo(it) }
            }
            val loader = AppManager.mCloneSpaceLoader
            val config = JSONObject()
                .put("origPackage", origPackage)
                .put("spaceUserId", userId)
                .put("instance", instance)
                .put("label", label)
                .put("hideRoot", loader.hideRoot())
                .put("disableFlagSecure", loader.disableFlagSecure())
                .put("daemonEnable", loader.daemonEnable())
                .toString().toByteArray(Charsets.UTF_8)
            val replacements = HashMap<String, ByteArray>()
            replacements[SHELL_CONFIG_ENTRY] = config
            // Desktop identity is the original app's icon plus the
            // CloneSpace badge. Never silently keep the template (host)
            // icon: if the badged icon cannot be generated or its entry
            // cannot be located, fail before installing a shell whose
            // desktop icon is indistinguishable from CloneSpace itself.
            val png = iconPng(ctx, origPackage)
                ?: throw IllegalStateException(
                    "无法生成带角标的桌面图标：$origPackage"
                )
            val iconEntries = shellIconEntries(template)
            if (iconEntries.isEmpty()) {
                throw IllegalStateException(
                    "壳模板中找不到桌面图标条目（mipmap/ic_launcher）"
                )
            }
            for (entry in iconEntries) {
                replacements[entry] = png
            }
            Log.i(TAG, "shell desktop icon entries replaced: $iconEntries")

            progress(50, Stage.PACKAGE)
            Log.i(TAG, "generating shell $origPackage -> $newPackage (update=$isUpdate)")
            val unsigned = File(workDir, "unsigned.apk")
            ApkRepackager.repackage(
                template, SHELL_TEMPLATE_PACKAGE, newPackage, unsigned,
                labelOverride = label,
                entryReplacements = replacements
            )
            progress(72, Stage.SIGN)
            val signed = File(workDir, "signed.apk")
            IndependentSigningKey.sign(ctx, unsigned, signed)

            progress(88, Stage.INSTALL)
            val (success, message) =
                installViaSession(ctx, listOf(signed), newPackage, isUpdate, progress)
            if (success) {
                // Record the shell (host) version: update prompts compare
                // it against the current host, not the original app.
                val hostVersion = pm.getPackageInfo(ctx.packageName, 0).longVersionCode
                IndependentStore.record(ctx, userId, origPackage, instance, hostVersion)
                // Home card reads the same name the shell shows on
                // desktop. The legacy fallback label (original + 分身)
                // is not persisted: legacy home cards never showed it,
                // and storing it on a shell update would rename the
                // card (possibly onto another clone's name).
                if (chosenLabel != null) {
                    CloneDisplayName.set(ctx, userId, origPackage, instance, label)
                }
                Log.i(TAG, "shell clone installed: $newPackage")
            }
            return success to message
        } finally {
            workDir.deleteRecursively()
        }
    }

    /**
     * Original app icon with the CloneSpace badge in the bottom-right
     * corner, rendered as PNG bytes (shell desktop icon), or null to keep
     * the template icon.
     */
    private fun iconPng(ctx: Context, origPackage: String): ByteArray? = try {
        val drawable: Drawable = ctx.packageManager.getApplicationIcon(origPackage)
        val size = 192
        val rendered = if (drawable is BitmapDrawable && drawable.bitmap != null) {
            Bitmap.createScaledBitmap(drawable.bitmap, size, size, true)
        } else {
            Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888).also { bmp ->
                val canvas = Canvas(bmp)
                drawable.setBounds(0, 0, size, size)
                drawable.draw(canvas)
            }
        }
        val bitmap = CloneIconBadge.withBadge(ctx, rendered)
        ByteArrayOutputStream().use { out ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
            out.toByteArray()
        }
    } catch (e: Exception) {
        Log.w(TAG, "render icon failed for $origPackage, keeping template icon", e)
        null
    }

    /**
     * Zip entries backing the shell manifest's launcher icon
     * (`@mipmap/ic_launcher`, plus the round variant when present).
     *
     * Release builds shorten resource paths (`res/o-.png`), so matching
     * entry names ending in `/ic_launcher.png` finds nothing — that was
     * why generated shells kept the template's CloneSpace icon on the
     * desktop. Resolve the real paths through resources.arsc instead;
     * the suffix match remains only as a fallback for unshortened
     * (debug) templates.
     */
    private fun shellIconEntries(template: File): Set<String> {
        return try {
            java.util.zip.ZipFile(template).use { zip ->
                val entryNames = HashSet<String>()
                val entries = zip.entries()
                while (entries.hasMoreElements()) {
                    entryNames.add(entries.nextElement().name)
                }
                val resolved = LinkedHashSet<String>()
                zip.getEntry("resources.arsc")?.let { arscEntry ->
                    val arsc = zip.getInputStream(arscEntry).use { it.readBytes() }
                    for (entryName in listOf("ic_launcher", "ic_launcher_round")) {
                        resolved.addAll(
                            ArscResourcePathFinder.findPaths(arsc, "mipmap", entryName)
                        )
                    }
                }
                resolved.retainAll(entryNames)
                if (resolved.isNotEmpty()) {
                    resolved
                } else {
                    entryNames.filterTo(LinkedHashSet()) { name ->
                        name.endsWith("/ic_launcher.png") ||
                            name.endsWith("/ic_launcher_round.png")
                    }
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "locate shell icon entries failed", e)
            emptySet()
        }
    }

    /**
     * Returns an error message when [newPackage] is already installed but
     * signed by something other than our dedicated key (or our key does not
     * exist yet, meaning any existing copy came from a lost key).
     */
    private fun signatureConflict(ctx: Context, newPackage: String): String? {
        val installedCert =
            IndependentStore.installedSigningCertificate(ctx, newPackage)
                ?: return null // not installed: no conflict possible
        val ourCert = IndependentSigningKey.existingCertificate(ctx)
            ?: return "已存在同名独立包 $newPackage，但签名密钥已丢失，" +
                "请先在系统设置中卸载该独立包后重试"
        return if (MessageDigest.isEqual(installedCert, ourCert.encoded)) {
            null
        } else {
            "已存在同名包 $newPackage 且签名不同，请先卸载它后重试"
        }
    }

    private fun openInstallPermissionSettings(ctx: Context) {
        try {
            ctx.startActivity(
                Intent(
                    Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                    Uri.parse("package:${ctx.packageName}")
                ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        } catch (e: Exception) {
            Log.w(TAG, "open install-permission settings failed", e)
        }
    }

    /**
     * Streams every signed APK (base + splits) into one PackageInstaller
     * session and waits for the system installer's verdict, launching its
     * confirmation UI when asked. MODE_FULL_INSTALL replaces the previous
     * copy wholesale, so an update whose split set changed (new language /
     * feature split, dropped split) still lands cleanly with data kept.
     */
    private fun installViaSession(
        ctx: Context,
        signedApks: List<File>,
        newPackage: String,
        isUpdate: Boolean,
        progress: (Int, Stage) -> Unit = { _, _ -> }
    ): Pair<Boolean, String> {
        val installer = ctx.packageManager.packageInstaller
        val params = PackageInstaller.SessionParams(
            PackageInstaller.SessionParams.MODE_FULL_INSTALL
        ).apply {
            setAppPackageName(newPackage)
            setSize(signedApks.sumOf { it.length() })
        }
        val sessionId = installer.createSession(params)
        val latch = CountDownLatch(1)
        val finished = AtomicBoolean(false)
        var result: Pair<Boolean, String> = false to "独立包安装未完成"

        fun finish(success: Boolean, message: String) {
            if (finished.compareAndSet(false, true)) {
                result = success to message
                latch.countDown()
            }
        }

        val action = ACTION_PREFIX + UUID.randomUUID()
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                val status = intent.getIntExtra(
                    PackageInstaller.EXTRA_STATUS,
                    PackageInstaller.STATUS_FAILURE
                )
                when (status) {
                    PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                        progress(95, Stage.WAIT)
                        val confirm = intent.getParcelableExtra(
                            Intent.EXTRA_INTENT, Intent::class.java
                        )
                        if (confirm == null) {
                            finish(false, "系统安装器未返回确认界面")
                        } else {
                            try {
                                context.startActivity(
                                    confirm.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                )
                            } catch (e: Exception) {
                                Log.e(TAG, "launch installer confirmation failed", e)
                                finish(false, "无法打开系统安装器：${e.message}")
                            }
                        }
                    }
                    PackageInstaller.STATUS_SUCCESS -> finish(
                        true,
                        if (isUpdate) "独立包已更新（数据保留）：$newPackage"
                        else "独立包已安装：$newPackage"
                    )
                    else -> {
                        val detail = intent.getStringExtra(
                            PackageInstaller.EXTRA_STATUS_MESSAGE
                        )
                        Log.w(TAG, "install status=$status detail=$detail")
                        finish(
                            false,
                            "系统安装器拒绝安装（状态 $status）" +
                                if (detail.isNullOrBlank()) "" else "：$detail"
                        )
                    }
                }
            }
        }

        var session: PackageInstaller.Session? = null
        try {
            ctx.registerReceiver(
                receiver, IntentFilter(action), Context.RECEIVER_NOT_EXPORTED
            )
            session = installer.openSession(sessionId)
            signedApks.forEachIndexed { index, signedApk ->
                // Session entry names are arbitrary; the manifest inside
                // each file carries its split identity.
                val entryName = if (index == 0) "base.apk" else "split_$index.apk"
                session.openWrite(entryName, 0, signedApk.length()).use { out ->
                    signedApk.inputStream().use { input -> input.copyTo(out) }
                    session.fsync(out)
                }
            }
            val callbackIntent = Intent(action).setPackage(ctx.packageName)
            val pendingIntent = PendingIntent.getBroadcast(
                ctx,
                requestCodes.incrementAndGet(),
                callbackIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE
            )
            session.commit(pendingIntent.intentSender)

            if (!latch.await(INSTALL_TIMEOUT_MINUTES, TimeUnit.MINUTES)) {
                finish(false, "等待系统安装器确认超时，独立包未安装")
            }
            if (!result.first) {
                try {
                    session.abandon()
                } catch (e: Exception) {
                    Log.w(TAG, "abandon session failed", e)
                }
            }
            return result
        } catch (e: Exception) {
            try {
                session?.abandon()
            } catch (abandonError: Exception) {
                Log.w(TAG, "abandon session after error failed", abandonError)
            }
            throw e
        } finally {
            try {
                ctx.unregisterReceiver(receiver)
            } catch (e: Exception) {
                Log.w(TAG, "unregister receiver failed", e)
            }
            try {
                session?.close()
            } catch (e: Exception) {
                Log.w(TAG, "close session failed", e)
            }
        }
    }
}
