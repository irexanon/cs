package com.silospace.app.util

import android.app.Activity
import android.app.AlertDialog
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.util.Log
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import androidx.core.content.FileProvider
import com.afollestad.materialdialogs.MaterialDialog
import com.silospace.app.R
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL

/**
 * In-app update check against GitHub Releases.
 *
 * Privacy: the only request is a plain GET to the public GitHub API with a
 * "SiloSpace/<version>" user agent. No identifiers are sent.
 */
object UpdateChecker {

    private const val TAG = "UpdateChecker"
    // Configure with your own GitHub Releases API URL when publishing updates.
    private const val API_URL = ""
    private const val PREFS = "update_check"
    private const val KEY_LAST_CHECK = "last_check"
    private const val KEY_IGNORED_TAG = "ignored_tag"
    private const val AUTO_CHECK_INTERVAL_MS = 24L * 60 * 60 * 1000

    private data class Release(
        val tag: String,
        val version: String,
        val notes: String,
        val apkUrl: String,
        val apkName: String,
        val apkSize: Long
    )

    fun currentVersion(context: Context): String = try {
        context.packageManager.getPackageInfo(context.packageName, 0).versionName ?: "0.0.0"
    } catch (e: Exception) {
        "0.0.0"
    }

    /**
     * @param manual true from the settings entry: always checks and reports
     * the result. false on main UI start: at most once per 24h, silent when
     * there is no update or the network fails, and respects "ignore".
     */
    @Volatile
    private var checking = false

    fun check(activity: Activity, manual: Boolean) {
        if (API_URL.isBlank()) {
            if (manual) toast(R.string.update_latest)
            return
        }
        if (checking) return
        val prefs = activity.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        if (!manual) {
            val last = prefs.getLong(KEY_LAST_CHECK, 0L)
            if (System.currentTimeMillis() - last < AUTO_CHECK_INTERVAL_MS) return
        }
        val current = currentVersion(activity)
        checking = true
        Thread {
            val release = try {
                fetchLatest(current)
            } catch (e: Exception) {
                Log.w(TAG, "Update check failed: ${e.message}")
                null
            }
            Handler(Looper.getMainLooper()).post {
                checking = false
                if (activity.isFinishing || activity.isDestroyed) return@post
                prefs.edit().putLong(KEY_LAST_CHECK, System.currentTimeMillis()).apply()
                when {
                    release == null -> if (manual) toast(R.string.update_check_failed)
                    compareVersions(release.version, current) > 0 -> {
                        if (manual || release.tag != prefs.getString(KEY_IGNORED_TAG, null)) {
                            showUpdateDialog(activity, release)
                        }
                    }
                    manual -> toast(R.string.update_latest)
                }
            }
        }.start()
    }

    private fun fetchLatest(currentVersion: String): Release {
        val conn = URL(API_URL).openConnection() as HttpURLConnection
        conn.connectTimeout = 10_000
        conn.readTimeout = 10_000
        conn.setRequestProperty("User-Agent", "SiloSpace/$currentVersion")
        conn.setRequestProperty("Accept", "application/vnd.github+json")
        try {
            if (conn.responseCode != HttpURLConnection.HTTP_OK) {
                throw IllegalStateException("HTTP ${conn.responseCode}")
            }
            val json = JSONObject(conn.inputStream.bufferedReader().use { it.readText() })
            val tag = json.optString("tag_name")
            val version = tag.removePrefix("v")
            val assets = json.optJSONArray("assets")
                ?: throw IllegalStateException("No assets")
            for (i in 0 until assets.length()) {
                val asset = assets.getJSONObject(i)
                val name = asset.optString("name")
                if (name.endsWith("_arm64-v8a-release.apk")) {
                    return Release(
                        tag = tag,
                        version = version,
                        notes = json.optString("body"),
                        apkUrl = asset.optString("browser_download_url"),
                        apkName = name,
                        apkSize = asset.optLong("size", -1L)
                    )
                }
            }
            throw IllegalStateException("No release APK asset")
        } finally {
            conn.disconnect()
        }
    }

    /** Numeric dotted compare: positive when [a] is newer than [b]. */
    private fun compareVersions(a: String, b: String): Int {
        val pa = a.split(".").map { it.toIntOrNull() ?: 0 }
        val pb = b.split(".").map { it.toIntOrNull() ?: 0 }
        for (i in 0 until maxOf(pa.size, pb.size)) {
            val diff = (pa.getOrElse(i) { 0 }) - (pb.getOrElse(i) { 0 })
            if (diff != 0) return diff
        }
        return 0
    }

    private fun showUpdateDialog(activity: Activity, release: Release) {
        val notes = release.notes.trim().take(1000)
        MaterialDialog(activity).show {
            title(text = activity.getString(R.string.update_available, release.version))
            message(
                text = notes.ifEmpty { activity.getString(R.string.update_no_notes) }
            )
            positiveButton(res = R.string.update_now) {
                downloadAndInstall(activity, release)
            }
            negativeButton(res = R.string.update_later)
            neutralButton(res = R.string.update_ignore) {
                activity.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                    .edit().putString(KEY_IGNORED_TAG, release.tag).apply()
            }
        }
    }

    private fun downloadAndInstall(activity: Activity, release: Release) {
        val dir = File(activity.cacheDir, "updates").apply { mkdirs() }
        val target = File(dir, release.apkName)
        // Reuse a complete earlier download (e.g. after granting the
        // install permission and coming back).
        if (target.exists() && release.apkSize > 0 && target.length() == release.apkSize) {
            install(activity, target)
            return
        }

        val progressBar = ProgressBar(
            activity, null, android.R.attr.progressBarStyleHorizontal
        ).apply { max = 100 }
        val percentText = TextView(activity)
        val container = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            val pad = (24 * resources.displayMetrics.density).toInt()
            setPadding(pad, pad / 2, pad, 0)
            addView(progressBar)
            addView(percentText)
        }
        var cancelled = false
        val dialog = AlertDialog.Builder(activity)
            .setTitle(activity.getString(R.string.update_downloading, release.version))
            .setView(container)
            .setCancelable(false)
            .setNegativeButton(R.string.cancel) { _, _ -> cancelled = true }
            .show()

        Thread {
            var error: String? = null
            try {
                val conn = URL(release.apkUrl).openConnection() as HttpURLConnection
                conn.connectTimeout = 15_000
                conn.readTimeout = 30_000
                conn.setRequestProperty(
                    "User-Agent", "SiloSpace/${currentVersion(activity)}"
                )
                try {
                    if (conn.responseCode != HttpURLConnection.HTTP_OK) {
                        throw IllegalStateException("HTTP ${conn.responseCode}")
                    }
                    val total = when {
                        release.apkSize > 0 -> release.apkSize
                        else -> conn.contentLengthLong
                    }
                    val tmp = File(dir, release.apkName + ".part")
                    conn.inputStream.use { input ->
                        FileOutputStream(tmp).use { output ->
                            val buffer = ByteArray(64 * 1024)
                            var downloaded = 0L
                            var lastPercent = -1
                            while (true) {
                                if (cancelled) throw InterruptedException("cancelled")
                                val read = input.read(buffer)
                                if (read < 0) break
                                output.write(buffer, 0, read)
                                downloaded += read
                                if (total > 0) {
                                    val percent = (downloaded * 100 / total).toInt()
                                    if (percent != lastPercent) {
                                        lastPercent = percent
                                        Handler(Looper.getMainLooper()).post {
                                            progressBar.progress = percent
                                            percentText.text = "$percent%"
                                        }
                                    }
                                }
                            }
                        }
                    }
                    if (total > 0 && tmp.length() != total) {
                        tmp.delete()
                        throw IllegalStateException(
                            "Size mismatch: ${tmp.length()} != $total"
                        )
                    }
                    if (target.exists()) target.delete()
                    if (!tmp.renameTo(target)) {
                        tmp.copyTo(target, overwrite = true)
                        tmp.delete()
                    }
                } finally {
                    conn.disconnect()
                }
            } catch (e: InterruptedException) {
                File(dir, release.apkName + ".part").delete()
                error = null
                Handler(Looper.getMainLooper()).post { dialog.dismiss() }
                return@Thread
            } catch (e: Exception) {
                Log.w(TAG, "Update download failed: ${e.message}")
                error = e.message
            }
            Handler(Looper.getMainLooper()).post {
                dialog.dismiss()
                if (activity.isFinishing || activity.isDestroyed) return@post
                if (error != null) toast(R.string.update_download_failed)
                else install(activity, target)
            }
        }.start()
    }

    private fun install(activity: Activity, apk: File) {
        if (!activity.packageManager.canRequestPackageInstalls()) {
            MaterialDialog(activity).show {
                title(res = R.string.update_install_permission_title)
                message(res = R.string.update_install_permission_message)
                positiveButton(res = R.string.update_go_settings) {
                    try {
                        activity.startActivity(
                            Intent(
                                Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                                Uri.parse("package:${activity.packageName}")
                            )
                        )
                    } catch (e: Exception) {
                        Log.w(TAG, "Open install settings failed: ${e.message}")
                    }
                }
                negativeButton(res = R.string.cancel)
            }
            return
        }
        val uri = FileProvider.getUriForFile(
            activity, "${activity.packageName}.fileprovider", apk
        )
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        try {
            activity.startActivity(intent)
        } catch (e: Exception) {
            Log.w(TAG, "Start installer failed: ${e.message}")
            toast(R.string.update_download_failed)
        }
    }
}
