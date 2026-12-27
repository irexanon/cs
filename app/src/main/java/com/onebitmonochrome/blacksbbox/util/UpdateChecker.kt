package com.onebitmonochrome.blacksbbox.util

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.util.Log
import androidx.preference.PreferenceManager
import com.afollestad.materialdialogs.MaterialDialog
import com.onebitmonochrome.blacksbbox.R
import org.json.JSONArray
import java.net.HttpURLConnection
import java.net.URL

/** Checks GitHub Releases of this project for a newer version and full release history. */
object UpdateChecker {
    const val REPO = "irexanon/cs"
    const val REPO_URL = "https://github.com/$REPO"
    const val RELEASES_URL = "$REPO_URL/releases"
    private const val API_URL = "https://api.github.com/repos/$REPO/releases?per_page=15"
    private const val TAG = "UpdateChecker"
    private const val KEY_LAST_AUTO_CHECK = "update_last_auto_check"
    private const val AUTO_CHECK_INTERVAL = 24L * 60 * 60 * 1000

    data class Release(
        val version: String,
        val notes: String,
        val url: String,
        val title: String = "",
        val publishedAt: String = "",
        val isPrerelease: Boolean = false
    )

    private val main = Handler(Looper.getMainLooper())

    fun currentVersion(context: Context): String =
        runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName }.getOrNull() ?: "?"

    fun check(activity: Activity) {
        val checking = MaterialDialog(activity).show {
            title(R.string.check_update)
            message(R.string.check_update_checking)
            cancelOnTouchOutside(false)
        }
        fetchLatest { release, error ->
            checking.dismiss()
            if (activity.isFinishing || activity.isDestroyed) return@fetchLatest
            val current = currentVersion(activity)
            when {
                error != null -> MaterialDialog(activity).show {
                    title(R.string.check_update)
                    message(R.string.check_update_failed)
                    positiveButton(R.string.check_update_open_page) { open(activity, RELEASES_URL) }
                    negativeButton(R.string.cancel)
                }
                release != null && isNewer(release.version, current) -> showNewVersion(activity, release)
                else -> MaterialDialog(activity).show {
                    title(R.string.check_update)
                    message(text = activity.getString(R.string.check_update_latest, current))
                    positiveButton(R.string.done)
                }
            }
        }
    }

    fun checkQuietly(activity: Activity) {
        val sp = PreferenceManager.getDefaultSharedPreferences(activity)
        val now = System.currentTimeMillis()
        if (now - sp.getLong(KEY_LAST_AUTO_CHECK, 0L) < AUTO_CHECK_INTERVAL) return
        sp.edit().putLong(KEY_LAST_AUTO_CHECK, now).apply()
        fetchLatest { release, _ ->
            if (activity.isFinishing || activity.isDestroyed) return@fetchLatest
            if (release != null && isNewer(release.version, currentVersion(activity))) showNewVersion(activity, release)
        }
    }

    fun fetchHistory(done: (List<Release>?, Exception?) -> Unit) {
        Thread {
            val result = try {
                Result.success(listReleases())
            } catch (e: Exception) {
                Log.w(TAG, "Release history fetch failed: ${e.message}")
                Result.failure(e)
            }
            main.post { done(result.getOrNull(), result.exceptionOrNull() as? Exception) }
        }.start()
    }

    private fun showNewVersion(activity: Activity, release: Release) {
        val formatted = ReleaseNotesFormatter.format(release.notes)
        MaterialDialog(activity).show {
            title(text = activity.getString(R.string.check_update_new_title, release.version))
            message(text = formatted.ifBlank { activity.getString(R.string.check_update_no_notes) })
            positiveButton(R.string.check_update_download) { open(activity, release.url) }
            negativeButton(R.string.check_update_later)
        }
    }

    private fun fetchLatest(done: (Release?, Exception?) -> Unit) {
        fetchHistory { list, error ->
            done(list?.firstOrNull(), error)
        }
    }

    fun listReleases(): List<Release> {
        val conn = URL(API_URL).openConnection() as HttpURLConnection
        try {
            conn.connectTimeout = 10_000
            conn.readTimeout = 10_000
            conn.setRequestProperty("Accept", "application/vnd.github+json")
            conn.setRequestProperty("User-Agent", "SwiftSpace-Android")
            if (conn.responseCode != HttpURLConnection.HTTP_OK) {
                throw IllegalStateException("HTTP ${conn.responseCode}")
            }
            val arr = JSONArray(conn.inputStream.bufferedReader().use { it.readText() })
            val out = ArrayList<Release>()
            for (i in 0 until arr.length()) {
                val r = arr.optJSONObject(i) ?: continue
                if (r.optBoolean("draft")) continue
                val tag = r.optString("tag_name")
                val version = tag.removePrefix("v")
                val publishedRaw = r.optString("published_at")
                val publishedDate = if (publishedRaw.length >= 10) publishedRaw.substring(0, 10) else ""
                out += Release(
                    version = version,
                    notes = r.optString("body"),
                    url = r.optString("html_url", RELEASES_URL),
                    title = r.optString("name", tag),
                    publishedAt = publishedDate,
                    isPrerelease = r.optBoolean("prerelease", false)
                )
            }
            return out
        } finally {
            conn.disconnect()
        }
    }

    fun isNewer(candidate: String, current: String): Boolean {
        fun split(v: String): Pair<List<Int>, String> {
            val clean = v.removePrefix("v")
            val core = clean.substringBefore('-')
            val suffix = if ('-' in clean) clean.substringAfter('-') else ""
            return core.split('.').map { it.toIntOrNull() ?: 0 } to suffix
        }
        val (a, aSuffix) = split(candidate)
        val (b, bSuffix) = split(current)
        for (i in 0 until maxOf(a.size, b.size)) {
            val x = a.getOrElse(i) { 0 }
            val y = b.getOrElse(i) { 0 }
            if (x != y) return x > y
        }
        return when {
            aSuffix == bSuffix -> false
            aSuffix.isEmpty() -> true
            bSuffix.isEmpty() -> false
            else -> aSuffix > bSuffix
        }
    }

    fun open(context: Context, url: String) {
        try {
            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (e: Exception) {
            Log.w(TAG, "Cannot open $url: ${e.message}")
        }
    }
}
