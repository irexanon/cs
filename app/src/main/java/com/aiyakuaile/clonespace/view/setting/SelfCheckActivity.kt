package com.aiyakuaile.clonespace.view.setting

import android.content.ClipData
import android.content.ClipboardManager
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.Environment
import android.provider.MediaStore
import com.aiyakuaile.clonespace.R
import com.aiyakuaile.clonespace.databinding.ActivitySelfCheckBinding
import com.aiyakuaile.clonespace.util.SelfCheck
import com.aiyakuaile.clonespace.util.inflate
import com.aiyakuaile.clonespace.util.toast
import com.aiyakuaile.clonespace.view.base.BaseActivity
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.concurrent.thread

/**
 * Runs the one-shot self-check for the current space and shows the
 * report; copy/download share it with the developer in one step
 * instead of a release-test-log round trip per issue.
 */
class SelfCheckActivity : BaseActivity() {

    private val viewBinding: ActivitySelfCheckBinding by inflate()
    private var userId: Int = 0
    private var report: String = ""
    private var running: Boolean = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(viewBinding.root)
        userId = intent.getIntExtra(EXTRA_USER_ID, 0)
        initToolbar(viewBinding.toolbarLayout.toolbar, R.string.nav_self_check, true)
        viewBinding.btnRerun.setOnClickListener { runCheck() }
        viewBinding.btnCopy.setOnClickListener { copyReport() }
        viewBinding.btnDownload.setOnClickListener { downloadReport() }
        runCheck()
    }

    private fun runCheck() {
        if (running) return
        running = true
        viewBinding.selfCheckStatus.text = getString(R.string.self_check_running)
        val ctx = applicationContext
        thread {
            val text = runCatching { SelfCheck.run(ctx, userId) }
                .getOrElse { "self-check failed: ${it.javaClass.simpleName}: ${it.message}" }
            runOnUiThread {
                running = false
                if (isFinishing || isDestroyed) return@runOnUiThread
                report = text
                viewBinding.selfCheckText.text = text
                viewBinding.selfCheckStatus.text = getString(R.string.self_check_done)
            }
        }
    }

    private fun copyReport() {
        if (report.isBlank()) {
            toast(R.string.self_check_running)
            return
        }
        val clipboard = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        clipboard.setPrimaryClip(ClipData.newPlainText("CloneSpace self-check", report))
        toast(R.string.log_copied)
    }

    private fun downloadReport() {
        if (report.isBlank()) {
            toast(R.string.self_check_running)
            return
        }
        val stamp = SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(Date())
        val fileName = "clonespace_selfcheck_space${userId + 1}_$stamp.log"
        val text = report
        thread {
            var uri: android.net.Uri? = null
            try {
                val values = ContentValues().apply {
                    put(MediaStore.Downloads.DISPLAY_NAME, fileName)
                    put(MediaStore.Downloads.MIME_TYPE, "text/plain")
                    put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS)
                    put(MediaStore.Downloads.IS_PENDING, 1)
                }
                uri = contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                    ?: throw IllegalStateException("insert returned null")
                contentResolver.openOutputStream(uri)?.use {
                    it.write(text.toByteArray(Charsets.UTF_8))
                } ?: throw IllegalStateException("openOutputStream returned null")
                values.clear()
                values.put(MediaStore.Downloads.IS_PENDING, 0)
                contentResolver.update(uri, values, null, null)
                runOnUiThread {
                    if (!isFinishing && !isDestroyed) {
                        toast(getString(R.string.log_download_saved, fileName))
                    }
                }
            } catch (e: Exception) {
                uri?.let { runCatching { contentResolver.delete(it, null, null) } }
                runOnUiThread {
                    if (!isFinishing && !isDestroyed) toast(R.string.log_download_failed)
                }
            }
        }
    }

    companion object {
        private const val EXTRA_USER_ID = "userID"

        fun start(context: Context, userId: Int) {
            context.startActivity(
                Intent(context, SelfCheckActivity::class.java)
                    .putExtra(EXTRA_USER_ID, userId)
            )
        }
    }
}
