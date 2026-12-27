package com.onebitmonochrome.blacksbbox.app.rocker

import android.app.Activity
import android.app.Application
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.Gravity
import android.widget.FrameLayout
import android.widget.RelativeLayout
import com.imuxuan.floatingview.FloatingMagnetView
import com.imuxuan.floatingview.FloatingView
import com.onebitmonochrome.blacksbbox.app.App
import com.onebitmonochrome.blacksbbox.util.LocationMotionPrefs
import com.onebitmonochrome.blacksbbox.widget.EnFloatView
import top.niunaijun.blackbox.app.BActivityThread
import top.niunaijun.blackbox.entity.location.BLocation
import top.niunaijun.blackbox.fake.frameworks.BLocationManager
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

/**
 * Manages the in-app Floating GPS Joystick AND simulated location motion
 * (radius jitter, walk, drive) inside cloned apps purely in the app layer
 * using Mikan's existing BLocationManager API.
 */
object RockerManager {

    private const val TAG = "RockerManager"
    private var isInitialized = false

    private const val Ea = 6378137.0
    private const val Eb = 6356725.0
    private const val MOTION_TICK_MS = 2500L

    private val handler = Handler(Looper.getMainLooper())
    private var motionRunnable: Runnable? = null
    private var currentHeadingDeg = Random.nextDouble(0.0, 360.0)
    private var activeActivities = 0
    private var anchorLat = Double.NaN
    private var anchorLng = Double.NaN

    fun init(application: Application?, userId: Int) {
        try {
            if (isInitialized) return
            if (application == null) return

            val pkg = BActivityThread.getAppPackageName()?.takeIf { it.isNotBlank() }
                ?: application.packageName

            if (BLocationManager.get().getPattern(userId, pkg) == BLocationManager.CLOSE_MODE) {
                Log.d(TAG, "Fake location disabled for $pkg (user $userId), skipping RockerManager")
                return
            }

            val config = LocationMotionPrefs.getConfig(userId, pkg, application)
            val needsJoystick = config.joystickEnabled
            val needsMotion = config.radiusMeters > 0f || config.moveMode != LocationMotionPrefs.MOVE_STATIC

            if (!needsJoystick && !needsMotion) {
                Log.d(TAG, "Static fake location with joystick off for $pkg")
                return
            }

            // Record initial anchor coordinate for bounded radius jitter
            BLocationManager.get().getLocation(userId, pkg)?.let { loc ->
                anchorLat = loc.latitude
                anchorLng = loc.longitude
            }

            if (needsJoystick) {
                val enFloatView = initFloatView()
                if (enFloatView is EnFloatView) {
                    enFloatView.setListener { angle: Float, distance: Float ->
                        // Scale movement noticeably (~8-25m per joystick tick)
                        val stepMeters = (distance * 15f).coerceAtLeast(1.5f)
                        changeLocation(stepMeters, angle, pkg, userId, updateAnchor = true)
                    }
                    Log.d(TAG, "Floating GPS joystick initialized for $pkg")
                }
            }

            application.registerActivityLifecycleCallbacks(
                object : BaseActivityLifecycleCallback {
                    override fun onActivityStarted(activity: Activity) {
                        super.onActivityStarted(activity)
                        activeActivities++
                        if (needsJoystick) {
                            try {
                                FloatingView.get().attach(activity)
                            } catch (e: Exception) {
                                Log.e(TAG, "Error attaching floating joystick: ${e.message}")
                            }
                        }
                        if (needsMotion && activeActivities == 1) {
                            startMotionTicker(userId, pkg, config)
                        }
                    }

                    override fun onActivityStopped(activity: Activity) {
                        super.onActivityStopped(activity)
                        activeActivities = (activeActivities - 1).coerceAtLeast(0)
                        if (needsJoystick) {
                            try {
                                FloatingView.get().detach(activity)
                            } catch (e: Exception) {
                                Log.e(TAG, "Error detaching floating joystick: ${e.message}")
                            }
                        }
                        if (activeActivities == 0) {
                            stopMotionTicker()
                        }
                    }
                }
            )

            isInitialized = true
            Log.d(TAG, "RockerManager active for $pkg (joystick=$needsJoystick, radius=${config.radiusMeters}, mode=${config.moveMode})")
        } catch (e: Exception) {
            Log.e(TAG, "Error initializing RockerManager: ${e.message}")
        }
    }

    private fun startMotionTicker(
        userId: Int,
        pkg: String,
        config: LocationMotionPrefs.CloneLocationConfig
    ) {
        stopMotionTicker()
        val task = object : Runnable {
            override fun run() {
                try {
                    if (BLocationManager.get().getPattern(userId, pkg) == BLocationManager.CLOSE_MODE) {
                        stopMotionTicker()
                        return
                    }
                    when (config.moveMode) {
                        LocationMotionPrefs.MOVE_WALK -> {
                            // ~1.4 m/s * 2.5s ≈ 3.5m per tick with smooth heading wander
                            currentHeadingDeg = (currentHeadingDeg + Random.nextDouble(-22.0, 22.0) + 360.0) % 360.0
                            changeLocation(3.5f, currentHeadingDeg.toFloat(), pkg, userId, updateAnchor = true)
                        }
                        LocationMotionPrefs.MOVE_CYCLE -> {
                            // ~5.5 m/s * 2.5s ≈ 13.75m per tick for smooth cycling motion
                            currentHeadingDeg = (currentHeadingDeg + Random.nextDouble(-16.0, 16.0) + 360.0) % 360.0
                            changeLocation(13.75f, currentHeadingDeg.toFloat(), pkg, userId, updateAnchor = true)
                        }
                        LocationMotionPrefs.MOVE_DRIVE -> {
                            // ~11 m/s * 2.5s ≈ 27.5m per tick with gentle road curves
                            currentHeadingDeg = (currentHeadingDeg + Random.nextDouble(-12.0, 12.0) + 360.0) % 360.0
                            changeLocation(27.5f, currentHeadingDeg.toFloat(), pkg, userId, updateAnchor = true)
                        }
                        else -> {
                            if (config.radiusMeters > 0f && !anchorLat.isNaN() && !anchorLng.isNaN()) {
                                applyBoundedJitter(anchorLat, anchorLng, config.radiusMeters, pkg, userId)
                            }
                        }
                    }
                } catch (e: Exception) {
                    Log.w(TAG, "Motion tick error: ${e.message}")
                }
                handler.postDelayed(this, MOTION_TICK_MS)
            }
        }
        motionRunnable = task
        handler.postDelayed(task, MOTION_TICK_MS)
    }

    private fun stopMotionTicker() {
        motionRunnable?.let { handler.removeCallbacks(it) }
        motionRunnable = null
    }

    private fun applyBoundedJitter(
        baseLat: Double,
        baseLng: Double,
        radiusMeters: Float,
        packageName: String,
        userId: Int
    ) {
        val dist = Random.nextDouble(0.0, radiusMeters.toDouble())
        val angle = Random.nextDouble(0.0, 360.0)
        val (newLat, newLng) = offsetLatLng(baseLat, baseLng, dist, angle)
        BLocationManager.get().setLocation(userId, packageName, BLocation(newLat, newLng))
    }

    private fun initFloatView(): FloatingMagnetView? {
        return try {
            val params = FrameLayout.LayoutParams(
                RelativeLayout.LayoutParams.WRAP_CONTENT,
                RelativeLayout.LayoutParams.WRAP_CONTENT
            )
            params.gravity = Gravity.START or Gravity.CENTER
            val view = EnFloatView(App.getContext())
            view.layoutParams = params
            FloatingView.get().customView(view)
            FloatingView.get().view
        } catch (e: Exception) {
            Log.e(TAG, "Error creating floating view: ${e.message}")
            null
        }
    }

    private fun changeLocation(
        distance: Float,
        angle: Float,
        packageName: String,
        userId: Int,
        updateAnchor: Boolean
    ) {
        try {
            val location = BLocationManager.get().getLocation(userId, packageName) ?: return
            val (newLat, newLng) = offsetLatLng(
                location.latitude,
                location.longitude,
                distance.toDouble(),
                angle.toDouble()
            )
            if (updateAnchor) {
                anchorLat = newLat
                anchorLng = newLng
            }
            BLocationManager.get().setLocation(userId, packageName, BLocation(newLat, newLng))
        } catch (e: Exception) {
            Log.e(TAG, "Error changing location: ${e.message}")
        }
    }

    private fun offsetLatLng(
        lat: Double,
        lng: Double,
        distanceMeters: Double,
        angleDeg: Double
    ): Pair<Double, Double> {
        val dx = distanceMeters * sin(angleDeg * Math.PI / 180.0)
        val dy = distanceMeters * cos(angleDeg * Math.PI / 180.0)
        val ec = Eb + (Ea - Eb) * (90.0 - lat) / 90.0
        val ed = ec * cos(lat * Math.PI / 180.0)
        val newLng = (dx / ed + lng * Math.PI / 180.0) * 180.0 / Math.PI
        val newLat = (dy / ec + lat * Math.PI / 180.0) * 180.0 / Math.PI
        return newLat to newLng
    }

    fun isActive(): Boolean = isInitialized

    fun checkPermissions(context: Context): Boolean = true

    fun cleanup() {
        stopMotionTicker()
        isInitialized = false
    }
}
