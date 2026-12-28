package com.silospace.app.util

import android.content.Context
import android.content.SharedPreferences
import android.hardware.biometrics.BiometricManager
import android.os.SystemClock
import android.util.Base64
import java.security.MessageDigest
import java.security.SecureRandom

/**
 * App lock state: PIN credential + unlock session.
 *
 * The PIN itself is never stored; only a salted SHA-256 hash lives in
 * host-private preferences. Session state is in-memory only, so a cold
 * start always begins locked when the lock is enabled.
 */
object AppLockManager {

    private const val PREFS = "app_lock"
    private const val KEY_ENABLED = "enabled"
    private const val KEY_SALT = "salt"
    private const val KEY_HASH = "hash"
    private const val KEY_PIN_LENGTH = "pin_length"
    private const val KEY_BIOMETRIC = "biometric"
    private const val KEY_FAILED = "failed_attempts"
    private const val KEY_LOCKOUT_UNTIL = "lockout_until_wall"

    const val MIN_PIN_LENGTH = 4
    const val MAX_PIN_LENGTH = 6

    /** Re-lock after the host UI has been in the background this long. */
    private const val RELOCK_AFTER_MS = 30_000L

    private const val MAX_FREE_ATTEMPTS = 5

    @Volatile
    private var sessionUnlocked = false

    @Volatile
    private var backgroundAtElapsed = 0L

    private fun prefs(context: Context): SharedPreferences =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun isEnabled(context: Context): Boolean =
        prefs(context).getBoolean(KEY_ENABLED, false)

    fun pinLength(context: Context): Int =
        prefs(context).getInt(KEY_PIN_LENGTH, MIN_PIN_LENGTH)

    fun isBiometricEnabled(context: Context): Boolean =
        prefs(context).getBoolean(KEY_BIOMETRIC, false)

    fun setBiometricEnabled(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_BIOMETRIC, enabled).apply()
    }

    /** True when the device has usable biometric hardware with an enrolled credential. */
    fun isBiometricAvailable(context: Context): Boolean {
        val manager = context.getSystemService(BiometricManager::class.java) ?: return false
        return manager.canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_WEAK) ==
            BiometricManager.BIOMETRIC_SUCCESS
    }

    fun setPin(context: Context, pin: String) {
        val salt = ByteArray(16)
        SecureRandom().nextBytes(salt)
        prefs(context).edit()
            .putBoolean(KEY_ENABLED, true)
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

    /** Clears failed-attempt state after a successful biometric unlock. */
    fun verifyPinReset(context: Context) {
        prefs(context).edit().putInt(KEY_FAILED, 0).putLong(KEY_LOCKOUT_UNTIL, 0L).apply()
    }

    private fun hash(salt: ByteArray, pin: String): ByteArray {
        val digest = MessageDigest.getInstance("SHA-256")
        digest.update(salt)
        digest.update(pin.toByteArray(Charsets.UTF_8))
        return digest.digest()
    }

    /**
     * Records a failed attempt and returns how long (ms) entry is now
     * locked out for: free for the first few, then escalating delays.
     */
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

    /** Called when the unlock screen is shown: the session is locked again
     *  until verified, so leaving via Back cannot bypass the gate. */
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

    /**
     * Whether entry must pass the lock right now: lock enabled and either
     * never unlocked in this process (cold start) or backgrounded >30s.
     */
    fun shouldLock(context: Context): Boolean {
        if (!isEnabled(context)) return false
        if (!sessionUnlocked) return true
        val bg = backgroundAtElapsed
        return bg != 0L && SystemClock.elapsedRealtime() - bg > RELOCK_AFTER_MS
    }
}
