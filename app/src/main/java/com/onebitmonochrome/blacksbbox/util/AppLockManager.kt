package com.onebitmonochrome.blacksbbox.util

import android.content.Context
import android.content.SharedPreferences
import android.hardware.biometrics.BiometricManager
import android.os.Build
import android.os.SystemClock
import android.util.Base64
import java.security.MessageDigest
import java.security.SecureRandom

/**
 * App Lock state: salted SHA-256 PIN credential, biometric unlock,
 * host unlock session, and per-clone lock rules (SiloSpace + Clone App Pro).
 */
object AppLockManager {

    private const val PREFS = "swiftspace_app_lock"
    private const val KEY_ENABLED = "enabled"
    private const val KEY_HOST_LOCK = "host_lock"
    private const val KEY_SALT = "salt"
    private const val KEY_HASH = "hash"
    private const val KEY_PIN_LENGTH = "pin_length"
    private const val KEY_BIOMETRIC = "biometric"
    private const val KEY_FAILED = "failed_attempts"
    private const val KEY_LOCKOUT_UNTIL = "lockout_until_wall"
    private const val KEY_LOCKED_CLONES = "locked_clones"

    const val MIN_PIN_LENGTH = 4
    const val MAX_PIN_LENGTH = 6

    private const val RELOCK_AFTER_MS = 30_000L
    private const val MAX_FREE_ATTEMPTS = 5

    @Volatile
    private var sessionUnlocked = false

    @Volatile
    private var backgroundAtElapsed = 0L

    private fun prefs(context: Context): SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun hasPin(context: Context): Boolean =
        prefs(context).getBoolean(KEY_ENABLED, false) &&
            !prefs(context).getString(KEY_HASH, null).isNullOrEmpty()

    fun isEnabled(context: Context): Boolean =
        hasPin(context) && prefs(context).getBoolean(KEY_HOST_LOCK, true)

    fun setHostLockEnabled(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_HOST_LOCK, enabled).apply()
    }

    fun pinLength(context: Context): Int =
        prefs(context).getInt(KEY_PIN_LENGTH, MIN_PIN_LENGTH)

    fun isBiometricEnabled(context: Context): Boolean =
        prefs(context).getBoolean(KEY_BIOMETRIC, false)

    fun setBiometricEnabled(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_BIOMETRIC, enabled).apply()
    }

    fun isBiometricAvailable(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return false
        return try {
            val manager = context.getSystemService(BiometricManager::class.java) ?: return false
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                manager.canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_WEAK) ==
                    BiometricManager.BIOMETRIC_SUCCESS
            } else {
                @Suppress("DEPRECATION")
                manager.canAuthenticate() == BiometricManager.BIOMETRIC_SUCCESS
            }
        } catch (_: Exception) {
            false
        }
    }

    fun setPin(context: Context, pin: String, enableHostLock: Boolean = true) {
        val salt = ByteArray(16)
        SecureRandom().nextBytes(salt)
        prefs(context).edit()
            .putBoolean(KEY_ENABLED, true)
            .putBoolean(KEY_HOST_LOCK, enableHostLock)
            .putString(KEY_SALT, Base64.encodeToString(salt, Base64.NO_WRAP))
            .putString(KEY_HASH, Base64.encodeToString(hash(salt, pin), Base64.NO_WRAP))
            .putInt(KEY_PIN_LENGTH, pin.length)
            .putInt(KEY_FAILED, 0)
            .putLong(KEY_LOCKOUT_UNTIL, 0L)
            .apply()
        markUnlocked()
    }

    fun disable(context: Context) {
        prefs(context).edit().clear().apply()
        sessionUnlocked = false
        backgroundAtElapsed = 0L
    }

    fun verifyPin(context: Context, pin: String): Boolean {
        val p = prefs(context)
        val salt64 = p.getString(KEY_SALT, null) ?: return false
        val hash64 = p.getString(KEY_HASH, null) ?: return false
        val salt = Base64.decode(salt64, Base64.NO_WRAP)
        val expected = Base64.decode(hash64, Base64.NO_WRAP)
        val ok = MessageDigest.isEqual(expected, hash(salt, pin))
        if (ok) {
            p.edit().putInt(KEY_FAILED, 0).putLong(KEY_LOCKOUT_UNTIL, 0L).apply()
        }
        return ok
    }

    fun verifyPinReset(context: Context) {
        prefs(context).edit().putInt(KEY_FAILED, 0).putLong(KEY_LOCKOUT_UNTIL, 0L).apply()
    }

    // ---- Per-Clone Lock (Clone App Pro) ----

    fun isCloneLocked(context: Context, cloneKey: String): Boolean {
        if (!hasPin(context)) return false
        val set = prefs(context).getStringSet(KEY_LOCKED_CLONES, emptySet()) ?: emptySet()
        return cloneKey in set
    }

    fun setCloneLocked(context: Context, cloneKey: String, locked: Boolean) {
        val current = (prefs(context).getStringSet(KEY_LOCKED_CLONES, emptySet()) ?: emptySet()).toMutableSet()
        if (locked) current.add(cloneKey) else current.remove(cloneKey)
        prefs(context).edit().putStringSet(KEY_LOCKED_CLONES, current).apply()
    }

    fun lockedCloneCount(context: Context): Int {
        if (!hasPin(context)) return 0
        return (prefs(context).getStringSet(KEY_LOCKED_CLONES, emptySet()) ?: emptySet()).size
    }

    private fun hash(salt: ByteArray, pin: String): ByteArray {
        val digest = MessageDigest.getInstance("SHA-256")
        digest.update(salt)
        digest.update(pin.toByteArray(Charsets.UTF_8))
        return digest.digest()
    }

    fun recordFailedAttempt(context: Context): Long {
        val p = prefs(context)
        val failed = p.getInt(KEY_FAILED, 0) + 1
        var lockoutMs = 0L
        if (failed >= MAX_FREE_ATTEMPTS) {
            val steps = failed - MAX_FREE_ATTEMPTS + 1
            lockoutMs = minOf(30_000L * steps, 300_000L)
        }
        p.edit()
            .putInt(KEY_FAILED, failed)
            .putLong(KEY_LOCKOUT_UNTIL, System.currentTimeMillis() + lockoutMs)
            .apply()
        return lockoutMs
    }

    fun lockoutRemainingMs(context: Context): Long {
        val until = prefs(context).getLong(KEY_LOCKOUT_UNTIL, 0L)
        return maxOf(0L, until - System.currentTimeMillis())
    }

    fun markLocked() {
        sessionUnlocked = false
        backgroundAtElapsed = 0L
    }

    fun markUnlocked() {
        sessionUnlocked = true
        backgroundAtElapsed = 0L
    }

    fun onHostUiBackgrounded() {
        if (sessionUnlocked) {
            backgroundAtElapsed = SystemClock.elapsedRealtime()
        }
    }

    fun shouldLock(context: Context): Boolean {
        if (!isEnabled(context)) return false
        if (!sessionUnlocked) return true
        val bg = backgroundAtElapsed
        return bg != 0L && SystemClock.elapsedRealtime() - bg > RELOCK_AFTER_MS
    }
}
