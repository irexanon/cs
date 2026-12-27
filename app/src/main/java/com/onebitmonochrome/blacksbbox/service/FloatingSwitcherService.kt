package com.onebitmonochrome.blacksbbox.service

import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.IBinder
import android.provider.Settings
import android.util.Log
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.core.content.ContextCompat
import com.onebitmonochrome.blacksbbox.R
import com.onebitmonochrome.blacksbbox.data.CloneStore
import com.onebitmonochrome.blacksbbox.util.PrivacyVaultManager
import top.niunaijun.blackbox.BlackBoxCore
import kotlin.concurrent.thread
import kotlin.math.abs

/**
 * Ported from Clone App Pro floating quick switcher concept.
 * Shows a compact draggable bubble overlay to jump straight into cloned apps over any screen.
 * Strictly gated behind Settings.canDrawOverlays() and user toggle.
 */
class FloatingSwitcherService : Service() {
    private var windowManager: WindowManager? = null
    private var bubbleView: View? = null
    private var panelView: View? = null
    private var bubbleParams: WindowManager.LayoutParams? = null
    private var panelParams: WindowManager.LayoutParams? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        if (!canDrawOverlays(this)) {
            stopSelf()
            return
        }
        windowManager = getSystemService(Context.WINDOW_SERVICE) as? WindowManager
        showBubble()
    }

    override fun onDestroy() {
        removeViewSafe(panelView)
        removeViewSafe(bubbleView)
        panelView = null
        bubbleView = null
        super.onDestroy()
    }

    private fun overlayType(): Int =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }

    private fun showBubble() {
        val wm = windowManager ?: return
        val size = dp(52)
        val icon = ImageView(this).apply {
            setImageResource(R.drawable.ic_boost_bolt)
            imageTintList = ColorStateList.valueOf(ContextCompat.getColor(this@FloatingSwitcherService, R.color.white))
            setPadding(dp(14), dp(14), dp(14), dp(14))
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(ContextCompat.getColor(this@FloatingSwitcherService, R.color.primary))
                setStroke(dp(2), ContextCompat.getColor(this@FloatingSwitcherService, R.color.primary_container))
            }
            elevation = dp(8).toFloat()
            contentDescription = getString(R.string.floating_switcher_title)
        }

        val params = WindowManager.LayoutParams(
            size,
            size,
            overlayType(),
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = dp(16)
            y = dp(240)
        }

        var startX = 0
        var startY = 0
        var touchX = 0f
        var touchY = 0f
        var moved = false

        icon.setOnTouchListener { _, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    startX = params.x
                    startY = params.y
                    touchX = event.rawX
                    touchY = event.rawY
                    moved = false
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = (event.rawX - touchX).toInt()
                    val dy = (event.rawY - touchY).toInt()
                    if (abs(dx) > dp(6) || abs(dy) > dp(6)) moved = true
                    params.x = startX + dx
                    params.y = startY + dy
                    runCatching { wm.updateViewLayout(icon, params) }
                    true
                }
                MotionEvent.ACTION_UP -> {
                    if (!moved) togglePanel()
                    true
                }
                else -> false
            }
        }

        bubbleParams = params
        bubbleView = icon
        runCatching { wm.addView(icon, params) }.onFailure {
            Log.w(TAG, "Unable to add floating bubble: ${it.message}")
            stopSelf()
        }
    }

    private fun togglePanel() {
        if (panelView != null) {
            removeViewSafe(panelView)
            panelView = null
            return
        }
        val wm = windowManager ?: return
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(12), dp(12), dp(12), dp(12))
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(22).toFloat()
                setColor(ContextCompat.getColor(this@FloatingSwitcherService, R.color.surface))
                setStroke(dp(1), ContextCompat.getColor(this@FloatingSwitcherService, R.color.outline_soft))
            }
            elevation = dp(12).toFloat()
        }

        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(4), dp(0), dp(4), dp(8))
        }
        header.addView(TextView(this).apply {
            text = getString(R.string.floating_switcher_title)
            setTextColor(ContextCompat.getColor(this@FloatingSwitcherService, R.color.primary_text))
            textSize = 14f
            setTypeface(typeface, Typeface.BOLD)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        })
        header.addView(TextView(this).apply {
            text = "✕"
            setTextColor(ContextCompat.getColor(this@FloatingSwitcherService, R.color.secondary_text))
            textSize = 15f
            setPadding(dp(10), dp(4), dp(6), dp(4))
            setOnClickListener {
                removeViewSafe(panelView)
                panelView = null
            }
        })
        card.addView(header)

        val listContainer = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val hiddenIds = if (PrivacyVaultManager.sessionUnlocked) emptySet() else PrivacyVaultManager.hiddenGroupIds(this)
        val clones = CloneStore.groups()
            .filterNot { it.id in hiddenIds }
            .flatMap { g -> CloneStore.groupClones(g.id).map { g.name to it } }
            .filterNot { (_, c) -> CloneStore.isHelper(c.packageName) }
            .take(12)

        if (clones.isEmpty()) {
            listContainer.addView(TextView(this).apply {
                text = getString(R.string.space_empty_clones)
                setTextColor(ContextCompat.getColor(this@FloatingSwitcherService, R.color.secondary_text))
                textSize = 13f
                setPadding(dp(6), dp(10), dp(6), dp(10))
            })
        } else {
            val pm = packageManager
            for ((groupName, clone) in clones) {
                val appLabel = clone.label?.takeIf { it.isNotBlank() }
                    ?: runCatching { pm.getApplicationLabel(pm.getApplicationInfo(clone.packageName, 0)).toString() }
                        .getOrDefault(clone.packageName)
                val row = TextView(this).apply {
                    text = "$appLabel  ·  $groupName"
                    setTextColor(ContextCompat.getColor(this@FloatingSwitcherService, R.color.primary_text))
                    textSize = 13f
                    setPadding(dp(12), dp(10), dp(12), dp(10))
                    background = GradientDrawable().apply {
                        shape = GradientDrawable.RECTANGLE
                        cornerRadius = dp(14).toFloat()
                        setColor(ContextCompat.getColor(this@FloatingSwitcherService, R.color.surface_container))
                    }
                    layoutParams = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT
                    ).apply { bottomMargin = dp(6) }
                    setOnClickListener {
                        removeViewSafe(panelView)
                        panelView = null
                        thread {
                            runCatching { BlackBoxCore.get().launchApk(clone.packageName, clone.userId) }
                        }
                    }
                }
                listContainer.addView(row)
            }
        }

        val scroll = ScrollView(this).apply {
            addView(listContainer)
            layoutParams = LinearLayout.LayoutParams(dp(232), LinearLayout.LayoutParams.WRAP_CONTENT)
        }
        card.addView(scroll)

        val pParams = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            overlayType(),
            WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = (bubbleParams?.x ?: dp(16)) + dp(12)
            y = (bubbleParams?.y ?: dp(240)) + dp(56)
        }
        panelParams = pParams
        panelView = card
        runCatching { wm.addView(card, pParams) }
    }

    private fun removeViewSafe(view: View?) {
        if (view != null) {
            runCatching { windowManager?.removeViewImmediate(view) }
        }
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    companion object {
        private const val TAG = "FloatingSwitcher"
        private const val PREFS = "swiftspace_floating_switcher"
        private const val KEY_ENABLED = "enabled"

        fun canDrawOverlays(context: Context): Boolean =
            Build.VERSION.SDK_INT < Build.VERSION_CODES.M || Settings.canDrawOverlays(context)

        fun isEnabled(context: Context): Boolean =
            context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .getBoolean(KEY_ENABLED, false) && canDrawOverlays(context)

        fun setEnabled(context: Context, enabled: Boolean) {
            context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .edit().putBoolean(KEY_ENABLED, enabled).apply()
            val intent = Intent(context, FloatingSwitcherService::class.java)
            if (enabled && canDrawOverlays(context)) {
                runCatching { context.startService(intent) }
            } else {
                runCatching { context.stopService(intent) }
            }
        }
    }
}
