package com.aiyakuaile.clonespace.view.log

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.aiyakuaile.clonespace.R
import com.aiyakuaile.clonespace.databinding.ActivityLogSessionsBinding
import com.aiyakuaile.clonespace.engine.core.log.CloneLog
import com.aiyakuaile.clonespace.util.inflate
import com.aiyakuaile.clonespace.util.toast
import com.aiyakuaile.clonespace.view.base.BaseActivity
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.concurrent.thread

/**
 * Log sessions of one clone (space + app). Every launch saves a new
 * session; tap a row for the detail viewer, trash icon / long-press
 * deletes that session.
 */
class LogSessionsActivity : BaseActivity() {

    private val viewBinding: ActivityLogSessionsBinding by inflate()

    private var userId: Int = 0
    private var shellPackage: String = ""
    private var packageName: String = ""
    private var appName: String = ""
    private var loading: Boolean = false
    private var running: Boolean = false

    private val adapter = SessionAdapter(
        onClick = { session ->
            LogActivity.start(this, userId, packageName, appName, session.fileName, shellPackage)
        },
        onDelete = { session -> confirmDelete(session) }
    )

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(viewBinding.root)
        userId = intent.getIntExtra(EXTRA_USER_ID, 0)
        shellPackage = intent.getStringExtra(EXTRA_SHELL_PACKAGE) ?: ""
        packageName = intent.getStringExtra(EXTRA_PACKAGE) ?: ""
        appName = intent.getStringExtra(EXTRA_APP_NAME) ?: packageName
        initToolbar(viewBinding.toolbarLayout.toolbar, R.string.log_title, true)
        viewBinding.logSessionList.layoutManager = LinearLayoutManager(this)
        viewBinding.logSessionList.adapter = adapter
    }

    override fun onResume() {
        super.onResume()
        loadSessions()
    }

    private fun loadSessions() {
        if (loading) return
        loading = true
        viewBinding.logSessionsStatus.text = getString(R.string.log_loading)
        thread {
            // Fresh snapshot into the current session before listing, so
            // size/crash badge reflect the running clone right now.
            val isRunning = if (shellPackage.isEmpty()) {
                LogCapture.finalizeCurrentSession(userId, packageName)
            } else false
            val sessions = if (shellPackage.isEmpty()) {
                CloneLog.listSessions(userId, packageName)
            } else {
                ShellLogs.listSessions(this, shellPackage, packageName)
            }
            runOnUiThread {
                loading = false
                if (isFinishing || isDestroyed) return@runOnUiThread
                running = isRunning
                adapter.running = isRunning
                adapter.submit(sessions)
                val total = sessions.sumOf { it.sizeBytes }
                viewBinding.logSessionsStatus.text = if (sessions.isEmpty()) {
                    getString(R.string.log_sessions_empty_status)
                } else {
                    getString(
                        R.string.log_sessions_status,
                        sessions.size, LogCapture.formatSize(total)
                    )
                }
                viewBinding.logSessionsEmpty.visibility =
                    if (sessions.isEmpty()) View.VISIBLE else View.GONE
                viewBinding.logSessionList.visibility =
                    if (sessions.isEmpty()) View.GONE else View.VISIBLE
            }
        }
    }

    private fun confirmDelete(session: CloneLog.SessionInfo) {
        MaterialAlertDialogBuilder(this)
            .setTitle(R.string.log_delete_session)
            .setMessage(
                getString(
                    R.string.log_delete_session_confirm,
                    formatTime(session.startTimeMillis),
                    LogCapture.formatSize(session.sizeBytes)
                )
            )
            .setPositiveButton(R.string.done) { _, _ ->
                thread {
                    val deleted = if (shellPackage.isEmpty()) {
                        CloneLog.deleteSession(userId, packageName, session.fileName)
                    } else {
                        ShellLogs.deleteSession(this@LogSessionsActivity, shellPackage, session.fileName)
                    }
                    runOnUiThread {
                        if (isFinishing || isDestroyed) return@runOnUiThread
                        toast(
                            if (deleted) R.string.log_session_deleted
                            else R.string.log_delete_failed
                        )
                        loadSessions()
                    }
                }
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    private fun formatTime(millis: Long): String =
        SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault()).format(Date(millis))

    private inner class SessionAdapter(
        private val onClick: (CloneLog.SessionInfo) -> Unit,
        private val onDelete: (CloneLog.SessionInfo) -> Unit
    ) : RecyclerView.Adapter<SessionAdapter.Holder>() {

        private var items: List<CloneLog.SessionInfo> = emptyList()
        var running: Boolean = false

        fun submit(sessions: List<CloneLog.SessionInfo>) {
            items = sessions
            notifyDataSetChanged()
        }

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): Holder {
            val view = LayoutInflater.from(parent.context)
                .inflate(R.layout.item_log_session, parent, false)
            return Holder(view)
        }

        override fun getItemCount(): Int = items.size

        override fun onBindViewHolder(holder: Holder, position: Int) {
            val session = items[position]
            holder.time.text = formatTime(session.startTimeMillis)
            holder.meta.text = getString(
                R.string.log_session_meta,
                LogCapture.formatSize(session.sizeBytes)
            )
            holder.crashBadge.visibility = if (session.hasCrash) View.VISIBLE else View.GONE
            holder.runningBadge.visibility =
                if (session.current && running) View.VISIBLE else View.GONE
            holder.itemView.setOnClickListener { onClick(session) }
            holder.itemView.setOnLongClickListener {
                onDelete(session)
                true
            }
            holder.delete.setOnClickListener { onDelete(session) }
        }

        inner class Holder(view: View) : RecyclerView.ViewHolder(view) {
            val time: TextView = view.findViewById(R.id.sessionTime)
            val meta: TextView = view.findViewById(R.id.sessionMeta)
            val crashBadge: TextView = view.findViewById(R.id.sessionCrashBadge)
            val runningBadge: TextView = view.findViewById(R.id.sessionRunningBadge)
            val delete: ImageView = view.findViewById(R.id.sessionDelete)
        }
    }

    companion object {
        private const val EXTRA_USER_ID = "userID"
        private const val EXTRA_PACKAGE = "packageName"
        private const val EXTRA_APP_NAME = "appName"
        private const val EXTRA_SHELL_PACKAGE = "shellPackage"

        fun start(
            context: Context, userId: Int, packageName: String, appName: String,
            shellPackage: String = ""
        ) {
            val intent = Intent(context, LogSessionsActivity::class.java).apply {
                putExtra(EXTRA_USER_ID, userId)
                putExtra(EXTRA_PACKAGE, packageName)
                putExtra(EXTRA_APP_NAME, appName)
                putExtra(EXTRA_SHELL_PACKAGE, shellPackage)
            }
            context.startActivity(intent)
        }
    }
}
