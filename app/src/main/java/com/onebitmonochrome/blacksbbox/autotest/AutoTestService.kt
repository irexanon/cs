package com.onebitmonochrome.blacksbbox.autotest

import android.app.Activity
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.IBinder
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import com.onebitmonochrome.blacksbbox.R
import com.onebitmonochrome.blacksbbox.view.autotest.AutoTestActivity
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.concurrent.thread

/**
 * Foreground service hosting the autonomous SwiftSpace QA runner so it stays alive
 * while cloned apps launch in :pN child processes, captures screenshots via MediaProjection,
 * and brings AutoTestActivity back cleanly after each app test.
 */
class AutoTestService : Service() {

    private var engine: AutoTestEngine? = null
    private var capturer: AutoTestScreenCapturer? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                engine?.cancel()
                return START_NOT_STICKY
            }
            ACTION_START -> {
                if (!isRunningFlag.compareAndSet(false, true)) {
                    return START_NOT_STICKY
                }
                val modeOrdinal = intent.getIntExtra(EXTRA_MODE, TestMode.ALL_APPS.ordinal)
                val mode = TestMode.values().getOrElse(modeOrdinal) { TestMode.ALL_APPS }
                val captureShots = intent.getBooleanExtra(EXTRA_SCREENSHOTS, true)
                val testGms = intent.getBooleanExtra(EXTRA_GMS_CYCLE, true)
                val autoClean = intent.getBooleanExtra(EXTRA_AUTO_CLEAN, true)
                val projCode = intent.getIntExtra(EXTRA_PROJ_CODE, Activity.RESULT_CANCELED)
                @Suppress("DEPRECATION")
                val projData: Intent? = intent.getParcelableExtra(EXTRA_PROJ_DATA)

                val wantsProjection = captureShots && projCode == Activity.RESULT_OK && projData != null
                startForegroundCompat(
                    title = getString(R.string.auto_test_title),
                    text = getString(R.string.auto_test_notif_starting),
                    percent = 0,
                    withMediaProjection = wantsProjection
                )

                val config = AutoTestConfig(
                    mode = mode,
                    captureScreenshots = captureShots,
                    testGmsCycle = testGms,
                    autoCleanTempClones = autoClean
                )

                // Obtain MediaProjection AFTER startForeground() (required on Android 14/15)
                if (wantsProjection && projData != null) {
                    runCatching {
                        val mpm = getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
                        val mp = mpm.getMediaProjection(projCode, projData)
                        if (mp != null) {
                            capturer = AutoTestScreenCapturer(this, mp)
                        }
                    }.onFailure { t ->
                        Log.w(TAG, "MediaProjection setup failed, falling back to telemetry-only: ${t.message}")
                    }
                }

                thread(name = "SwiftSpaceAutoTest") {
                    try {
                        val runner = AutoTestEngine(
                            context = applicationContext,
                            config = config,
                            screenCapturer = capturer,
                            bringHomeCallback = { bringUiToFront() },
                            onProgress = { progress ->
                                _progress.postValue(progress)
                                if (progress.running) {
                                    updateNotification(progress.stageTitle, progress.stepDetail, progress.percent)
                                }
                            }
                        )
                        engine = runner
                        runner.run()
                    } finally {
                        runCatching { capturer?.close() }
                        capturer = null
                        engine = null
                        isRunningFlag.set(false)
                        stopForegroundCompat()
                        stopSelf()
                    }
                }
            }
        }
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        engine?.cancel()
        runCatching { capturer?.close() }
        capturer = null
        isRunningFlag.set(false)
        super.onDestroy()
    }

    private fun bringUiToFront() {
        runCatching {
            val intent = AutoTestActivity.bringToFrontIntent(applicationContext)
            startActivity(intent)
        }.onFailure { t ->
            Log.w(TAG, "bringUiToFront failed: ${t.message}")
        }
    }

    private fun startForegroundCompat(title: String, text: String, percent: Int, withMediaProjection: Boolean) {
        ensureChannel()
        val notif = buildNotification(title, text, percent)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            val type = if (withMediaProjection) {
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION or ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
            } else {
                ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
            }
            startForeground(NOTIF_ID, notif, type)
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && withMediaProjection) {
            startForeground(NOTIF_ID, notif, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION)
        } else {
            startForeground(NOTIF_ID, notif)
        }
    }

    private fun stopForegroundCompat() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            stopForeground(STOP_FOREGROUND_REMOVE)
        } else {
            @Suppress("DEPRECATION")
            stopForeground(true)
        }
    }

    private fun updateNotification(title: String, text: String, percent: Int) {
        runCatching {
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            nm.notify(NOTIF_ID, buildNotification(title, text, percent))
        }
    }

    private fun buildNotification(title: String, text: String, percent: Int): Notification {
        val piFlags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        } else {
            PendingIntent.FLAG_UPDATE_CURRENT
        }
        val openPi = PendingIntent.getActivity(
            this,
            101,
            AutoTestActivity.bringToFrontIntent(this),
            piFlags
        )
        val stopPi = PendingIntent.getService(
            this,
            102,
            Intent(this, AutoTestService::class.java).setAction(ACTION_STOP),
            piFlags
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_health_check)
            .setContentTitle(title.ifBlank { getString(R.string.auto_test_title) })
            .setContentText(text)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setProgress(100, percent.coerceIn(0, 100), percent <= 0)
            .setContentIntent(openPi)
            .addAction(R.drawable.ic_stop_circle, getString(R.string.auto_test_stop), stopPi)
            .build()
    }

    private fun ensureChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            if (nm.getNotificationChannel(CHANNEL_ID) == null) {
                val ch = NotificationChannel(
                    CHANNEL_ID,
                    getString(R.string.auto_test_title),
                    NotificationManager.IMPORTANCE_LOW
                ).apply {
                    description = getString(R.string.auto_test_subtitle)
                }
                nm.createNotificationChannel(ch)
            }
        }
    }

    companion object {
        private const val TAG = "AutoTestService"
        private const val CHANNEL_ID = "swiftspace_auto_test"
        private const val NOTIF_ID = 4208

        const val ACTION_START = "com.onebitmonochrome.blacksbbox.autotest.START"
        const val ACTION_STOP = "com.onebitmonochrome.blacksbbox.autotest.STOP"

        private const val EXTRA_MODE = "mode"
        private const val EXTRA_SCREENSHOTS = "screenshots"
        private const val EXTRA_GMS_CYCLE = "gms_cycle"
        private const val EXTRA_AUTO_CLEAN = "auto_clean"
        private const val EXTRA_PROJ_CODE = "proj_code"
        private const val EXTRA_PROJ_DATA = "proj_data"

        private val isRunningFlag = AtomicBoolean(false)
        private val _progress = MutableLiveData<AutoTestProgress>(AutoTestProgress())
        val progressLiveData: LiveData<AutoTestProgress> = _progress

        fun isRunning(): Boolean = isRunningFlag.get()

        fun start(
            context: Context,
            config: AutoTestConfig,
            projectionResultCode: Int = Activity.RESULT_CANCELED,
            projectionData: Intent? = null
        ) {
            val intent = Intent(context, AutoTestService::class.java).apply {
                action = ACTION_START
                putExtra(EXTRA_MODE, config.mode.ordinal)
                putExtra(EXTRA_SCREENSHOTS, config.captureScreenshots)
                putExtra(EXTRA_GMS_CYCLE, config.testGmsCycle)
                putExtra(EXTRA_AUTO_CLEAN, config.autoCleanTempClones)
                putExtra(EXTRA_PROJ_CODE, projectionResultCode)
                if (projectionData != null) putExtra(EXTRA_PROJ_DATA, projectionData)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }

        fun stop(context: Context) {
            val intent = Intent(context, AutoTestService::class.java).setAction(ACTION_STOP)
            runCatching { context.startService(intent) }
        }
    }
}
