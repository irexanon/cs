package com.silospace.app.view.switcher

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.provider.Settings
import android.text.TextUtils
import android.util.Log
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.silospace.app.R
import com.silospace.engine.CloneSpaceCore
import com.silospace.engine.core.log.CloneLog
import com.silospace.engine.utils.compat.CloneDisplayName
import com.silospace.app.util.independent.IndependentStore
import com.silospace.app.view.apps.AppsAdapter
import com.silospace.app.view.log.ShellLogs
import com.silospace.app.view.main.MainActivity
import java.io.File
import kotlin.concurrent.thread
import kotlin.math.hypot

class FloatingSwitcherService : Service() {

    private data class SwitcherEntry(
        val userId: Int,
        val packageName: String,
        val label: String,
        val icon: Drawable?,
        val isRunning: Boolean,
        val isIndependent: Boolean,
        val independentInstance: Int
    )

    private var windowManager: WindowManager? = null
    private var bubbleView: FrameLayout? = null
    private var bubbleParams: WindowManager.LayoutParams? = null
    private var panelView: LinearLayout? = null
    private var panelParams: WindowManager.LayoutParams? = null
    private var listContainer: LinearLayout? = null

    private val mainHandler = Handler(Looper.getMainLooper())
    private var isForegroundStarted = false

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        ensureForeground()
        if (!Settings.canDrawOverlays(this)) {
            stopSelf()
            return
        }
        windowManager = getSystemService(Context.WINDOW_SERVICE) as? WindowManager
        showBubble()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_HIDE_BUBBLE) {
            FloatingSwitcherManager.setEnabled(this, false)
            stopSelf()
            return START_NOT_STICKY
        }
        ensureForeground()
        if (!FloatingSwitcherManager.isEnabled(this) || !Settings.canDrawOverlays(this)) {
            stopSelf()
            return START_NOT_STICKY
        }
        if (bubbleView == null) {
            showBubble()
        }
        return START_STICKY
    }

    override fun onDestroy() {
        removePanel()
        removeBubble()
        super.onDestroy()
    }

    private fun ensureForeground() {
        if (isForegroundStarted) return
        createNotificationChannel()
        val notification = buildNotification()
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                startForeground(
                    NOTIF_ID,
                    notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
                )
            } else {
                startForeground(NOTIF_ID, notification)
            }
            isForegroundStarted = true
        } catch (t: Throwable) {
            Log.e(TAG, "startForeground failed: ${t.message}")
            stopSelf()
        }
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        if (nm.getNotificationChannel(CHANNEL_ID) == null) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                getString(R.string.floating_switcher_notif_channel),
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                setShowBadge(false)
            }
            nm.createNotificationChannel(channel)
        }
    }

    private fun buildNotification(): Notification {
        val openHomeIntent = Intent(this, MainActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        }
        val openPending = PendingIntent.getActivity(
            this,
            0,
            openHomeIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val stopIntent = Intent(this, FloatingSwitcherService::class.java).apply {
            action = ACTION_HIDE_BUBBLE
        }
        val stopPending = PendingIntent.getService(
            this,
            1,
            stopIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_layers)
            .setContentTitle(getString(R.string.floating_switcher_notif_title))
            .setContentText(getString(R.string.floating_switcher_notif_text))
            .setContentIntent(openPending)
            .setOngoing(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .addAction(0, getString(R.string.floating_switcher_stop), stopPending)
            .build()
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    private fun showBubble() {
        val wm = windowManager ?: return
        if (bubbleView != null) return

        val bubbleSize = dp(52)
        val root = FrameLayout(this).apply {
            contentDescription = getString(R.string.floating_switcher_toggle_desc)
            isClickable = true
            isFocusable = true
            elevation = dp(6).toFloat()
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(ContextCompat.getColor(this@FloatingSwitcherService, R.color.brand_cream))
                setStroke(dp(2), ContextCompat.getColor(this@FloatingSwitcherService, R.color.brand_indigo))
            }
        }
        val icon = ImageView(this).apply {
            layoutParams = FrameLayout.LayoutParams(dp(24), dp(24), Gravity.CENTER)
            setImageResource(R.drawable.ic_layers)
            setColorFilter(ContextCompat.getColor(this@FloatingSwitcherService, R.color.brand_indigo))
            contentDescription = null
        }
        root.addView(icon)

        val overlayType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }

        val screenHeight = resources.displayMetrics.heightPixels
        val params = WindowManager.LayoutParams(
            bubbleSize,
            bubbleSize,
            overlayType,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = dp(10)
            y = (screenHeight * 0.35f).toInt()
        }

        attachBubbleTouchListener(root, params)
        try {
            wm.addView(root, params)
            bubbleView = root
            bubbleParams = params
        } catch (t: Throwable) {
            Log.e(TAG, "Failed to attach floating bubble: ${t.message}")
            stopSelf()
        }
    }

    private fun attachBubbleTouchListener(
        view: View,
        params: WindowManager.LayoutParams
    ) {
        val touchSlop = ViewConfiguration.get(this).scaledTouchSlop
        view.setOnTouchListener(object : View.OnTouchListener {
            private var startX = 0
            private var startY = 0
            private var touchX = 0f
            private var touchY = 0f
            private var dragged = false

            override fun onTouch(v: View, event: MotionEvent): Boolean {
                when (event.actionMasked) {
                    MotionEvent.ACTION_DOWN -> {
                        startX = params.x
                        startY = params.y
                        touchX = event.rawX
                        touchY = event.rawY
                        dragged = false
                        return true
                    }
                    MotionEvent.ACTION_MOVE -> {
                        val dx = event.rawX - touchX
                        val dy = event.rawY - touchY
                        if (hypot(dx.toDouble(), dy.toDouble()) > touchSlop) {
                            dragged = true
                        }
                        if (dragged) {
                            val maxW = (resources.displayMetrics.widthPixels - v.width).coerceAtLeast(0)
                            val maxH = (resources.displayMetrics.heightPixels - v.height).coerceAtLeast(0)
                            params.x = (startX + dx.toInt()).coerceIn(0, maxW)
                            params.y = (startY + dy.toInt()).coerceIn(dp(24), maxH)
                            try {
                                windowManager?.updateViewLayout(v, params)
                            } catch (_: Throwable) {
                            }
                        }
                        return true
                    }
                    MotionEvent.ACTION_UP -> {
                        if (!dragged) {
                            v.performClick()
                            togglePanel()
                        } else {
                            val screenW = resources.displayMetrics.widthPixels
                            val maxW = (screenW - v.width).coerceAtLeast(0)
                            params.x = if (params.x + v.width / 2 < screenW / 2) dp(8) else maxW - dp(8)
                            try {
                                windowManager?.updateViewLayout(v, params)
                            } catch (_: Throwable) {
                            }
                        }
                        return true
                    }
                }
                return false
            }
        })
    }

    private fun togglePanel() {
        if (panelView != null) {
            removePanel()
        } else {
            showPanel()
        }
    }

    private fun showPanel() {
        val wm = windowManager ?: return
        if (panelView != null) return

        val indigo = ContextCompat.getColor(this, R.color.brand_indigo)
        val cream = ContextCompat.getColor(this, R.color.brand_cream)
        val primaryText = ContextCompat.getColor(this, R.color.primary_text)
        val secondaryText = ContextCompat.getColor(this, R.color.secondary_text)
        val stroke = ContextCompat.getColor(this, R.color.card_stroke)

        val panel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            elevation = dp(12).toFloat()
            setPadding(dp(14), dp(10), dp(14), dp(14))
            background = GradientDrawable().apply {
                setColor(cream)
                cornerRadius = dp(20).toFloat()
                setStroke(dp(1), stroke)
            }
        }

        // Header row with 48dp close touch target
        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val titleView = TextView(this).apply {
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            text = getString(R.string.floating_switcher_panel_title)
            setTextColor(indigo)
            textSize = 15f
            setTypeface(typeface, android.graphics.Typeface.BOLD)
        }
        val closeBtn = FrameLayout(this).apply {
            layoutParams = LinearLayout.LayoutParams(dp(48), dp(48))
            isClickable = true
            isFocusable = true
            contentDescription = getString(R.string.cancel)
            setOnClickListener { removePanel() }
            addView(ImageView(this@FloatingSwitcherService).apply {
                layoutParams = FrameLayout.LayoutParams(dp(20), dp(20), Gravity.CENTER)
                setImageResource(R.drawable.ic_clear_data)
                setColorFilter(secondaryText)
                contentDescription = null
            })
        }
        header.addView(titleView)
        header.addView(closeBtn)
        panel.addView(header)

        // Scrollable container for active/installed clones
        val scroll = ScrollView(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                topMargin = dp(4)
            }
            isVerticalScrollBarEnabled = true
        }
        val rows = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }
        val loadingText = TextView(this).apply {
            text = getString(R.string.loading_processing)
            setTextColor(secondaryText)
            textSize = 13f
            setPadding(dp(4), dp(8), dp(4), dp(8))
        }
        rows.addView(loadingText)
        scroll.addView(rows)
        panel.addView(scroll)
        listContainer = rows

        // CloneSpace Home quick button (48dp height)
        val homeBtn = TextView(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                dp(48)
            ).apply {
                topMargin = dp(10)
            }
            gravity = Gravity.CENTER
            text = getString(R.string.floating_switcher_home)
            setTextColor(Color.WHITE)
            textSize = 13.5f
            setTypeface(typeface, android.graphics.Typeface.BOLD)
            background = GradientDrawable().apply {
                setColor(indigo)
                cornerRadius = dp(12).toFloat()
            }
            setOnClickListener {
                removePanel()
                val homeIntent = Intent(this@FloatingSwitcherService, MainActivity::class.java).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                }
                startActivity(homeIntent)
            }
        }
        panel.addView(homeBtn)

        val overlayType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }
        val params = WindowManager.LayoutParams(
            dp(264),
            WindowManager.LayoutParams.WRAP_CONTENT,
            overlayType,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.CENTER
        }

        panel.setOnTouchListener { _, event ->
            if (event.actionMasked == MotionEvent.ACTION_OUTSIDE) {
                removePanel()
                true
            } else {
                false
            }
        }

        try {
            wm.addView(panel, params)
            panelView = panel
            panelParams = params
            loadSwitcherEntries()
        } catch (t: Throwable) {
            Log.e(TAG, "Failed to attach switcher panel: ${t.message}")
            listContainer = null
            panelView = null
            panelParams = null
        }
    }

    private fun loadSwitcherEntries() {
        thread {
            val entries = mutableListOf<SwitcherEntry>()
            try {
                val core = CloneSpaceCore.get()
                val pm = CloneSpaceCore.getPackageManager()
                val hostPm = packageManager
                val users = core.users.orEmpty()
                for (user in users) {
                    val spaceSuffix = if (users.size > 1) " · ${getString(R.string.space_name, user.id + 1)}" else ""
                    val virtualApps = try {
                        core.getInstalledApplications(0, user.id).orEmpty()
                    } catch (_: Throwable) {
                        emptyList()
                    }
                    for (appInfo in virtualApps) {
                        val pkg = appInfo.packageName ?: continue
                        if (core.isCloneSpaceApp(pkg)) continue
                        if (com.silospace.engine.core.GmsCore.isGoogleAppOrService(pkg)) continue
                        val customName = CloneDisplayName.get(this, user.id, pkg)
                        val baseLabel = customName ?: try {
                            pm.getApplicationLabel(appInfo).toString()
                        } catch (_: Throwable) {
                            pkg
                        }
                        val icon = try {
                            pm.getApplicationIcon(appInfo)
                        } catch (_: Throwable) {
                            null
                        }
                        val running = try {
                            CloneLog.getLivePids(user.id, pkg).any { isGuestSlotPid(it) }
                        } catch (_: Throwable) {
                            false
                        }
                        entries += SwitcherEntry(
                            userId = user.id,
                            packageName = pkg,
                            label = "$baseLabel$spaceSuffix",
                            icon = icon,
                            isRunning = running,
                            isIndependent = false,
                            independentInstance = 0
                        )
                    }

                    val shells = try {
                        IndependentStore.listInstances(this, user.id)
                    } catch (_: Throwable) {
                        emptyList()
                    }
                    for (shell in shells) {
                        val origInfo = try {
                            hostPm.getApplicationInfo(shell.orig, 0)
                        } catch (_: Throwable) {
                            null
                        }
                        val info = origInfo ?: try {
                            hostPm.getApplicationInfo(shell.packageName, 0)
                        } catch (_: Throwable) {
                            null
                        }
                        val customName = try {
                            CloneDisplayName.get(this, user.id, shell.orig, shell.instance)
                        } catch (_: Throwable) {
                            null
                        }
                        val baseLabel = customName ?: info?.let { hostPm.getApplicationLabel(it).toString() } ?: shell.orig
                        val icon = info?.let {
                            try {
                                hostPm.getApplicationIcon(it)
                            } catch (_: Throwable) {
                                null
                            }
                        }
                        val running = try {
                            ShellLogs.isShellProcessAlive(this, shell.packageName)
                        } catch (_: Throwable) {
                            false
                        }
                        entries += SwitcherEntry(
                            userId = user.id,
                            packageName = shell.orig,
                            label = "$baseLabel$spaceSuffix",
                            icon = icon,
                            isRunning = running,
                            isIndependent = true,
                            independentInstance = shell.instance
                        )
                    }
                }
            } catch (t: Throwable) {
                Log.w(TAG, "Error loading switcher entries: ${t.message}")
            }

            val sorted = entries
                .sortedWith(compareByDescending<SwitcherEntry> { it.isRunning }.thenBy { it.label.lowercase() })
                .take(MAX_VISIBLE_ENTRIES)

            mainHandler.post {
                renderEntries(sorted)
            }
        }
    }

    private fun renderEntries(entries: List<SwitcherEntry>) {
        val container = listContainer ?: return
        if (panelView == null) return
        container.removeAllViews()

        if (entries.isEmpty()) {
            val empty = TextView(this).apply {
                text = getString(R.string.floating_switcher_empty)
                setTextColor(ContextCompat.getColor(this@FloatingSwitcherService, R.color.secondary_text))
                textSize = 13f
                setPadding(dp(4), dp(12), dp(4), dp(12))
            }
            container.addView(empty)
            return
        }

        val surface = ContextCompat.getColor(this, R.color.surface)
        val stroke = ContextCompat.getColor(this, R.color.card_stroke)
        val primaryText = ContextCompat.getColor(this, R.color.primary_text)
        val runningDotColor = ContextCompat.getColor(this, R.color.status_running_dot)

        entries.forEachIndexed { index, entry ->
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                minimumHeight = dp(48)
                setPadding(dp(10), dp(6), dp(10), dp(6))
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply {
                    if (index > 0) topMargin = dp(6)
                }
                background = GradientDrawable().apply {
                    setColor(surface)
                    cornerRadius = dp(12).toFloat()
                    setStroke(dp(1), stroke)
                }
                isClickable = true
                isFocusable = true
                setOnClickListener {
                    removePanel()
                    launchEntry(entry)
                }
            }

            val iconView = ImageView(this).apply {
                layoutParams = LinearLayout.LayoutParams(dp(34), dp(34))
                contentDescription = entry.label
            }
            AppsAdapter.bindUniformIcon(iconView, entry.icon, 9f)
            row.addView(iconView)

            val labelView = TextView(this).apply {
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                    marginStart = dp(10)
                    marginEnd = dp(8)
                }
                text = entry.label
                setTextColor(primaryText)
                textSize = 13.5f
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
            }
            row.addView(labelView)

            if (entry.isRunning) {
                val dot = View(this).apply {
                    layoutParams = LinearLayout.LayoutParams(dp(8), dp(8))
                    background = GradientDrawable().apply {
                        shape = GradientDrawable.OVAL
                        setColor(runningDotColor)
                    }
                }
                row.addView(dot)
            }
            container.addView(row)
        }
    }

    private fun launchEntry(entry: SwitcherEntry) {
        thread {
            try {
                if (entry.isIndependent) {
                    val shellPkg = IndependentStore.independentPackageName(
                        entry.userId,
                        entry.packageName,
                        entry.independentInstance
                    )
                    val launchIntent = packageManager.getLaunchIntentForPackage(shellPkg)
                    if (launchIntent != null) {
                        launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        startActivity(launchIntent)
                    }
                } else {
                    CloneSpaceCore.get().launchApk(entry.packageName, entry.userId)
                }
            } catch (t: Throwable) {
                Log.w(TAG, "Failed to launch from switcher: ${t.message}")
            }
        }
    }

    private fun isGuestSlotPid(pid: Int): Boolean = try {
        val cmdline = File("/proc/$pid/cmdline")
            .readBytes().takeWhile { it != 0.toByte() }
            .toByteArray().toString(Charsets.UTF_8)
        cmdline.matches(Regex(".*:p\\d+"))
    } catch (_: Throwable) {
        false
    }

    private fun removePanel() {
        val panel = panelView ?: return
        try {
            windowManager?.removeViewImmediate(panel)
        } catch (_: Throwable) {
        }
        panelView = null
        panelParams = null
        listContainer = null
    }

    private fun removeBubble() {
        val bubble = bubbleView ?: return
        try {
            windowManager?.removeViewImmediate(bubble)
        } catch (_: Throwable) {
        }
        bubbleView = null
        bubbleParams = null
    }

    companion object {
        private const val TAG = "FloatingSwitcherService"
        private const val CHANNEL_ID = "silospace_switcher"
        private const val NOTIF_ID = 7081
        private const val MAX_VISIBLE_ENTRIES = 8
        private const val ACTION_HIDE_BUBBLE = "com.silospace.app.HIDE_SWITCHER"
    }
}
