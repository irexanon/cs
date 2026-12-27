package com.onebitmonochrome.blacksbbox.util

import android.content.Context
import android.content.SharedPreferences
import android.util.Base64
import java.security.MessageDigest
import java.security.SecureRandom

/**
 * Ported from Clone App Pro Privacy Vault concept.
 * Allows marking spaces as Hidden, protecting them behind a salted SHA-256 Vault PIN,
 * and configuring an optional Decoy PIN that opens a safe empty decoy view.
 */
object PrivacyVaultManager {
    private const val PREFS = "swiftspace_privacy_vault"
    private const val KEY_HIDDEN_GROUPS = "hidden_group_ids"
    private const val KEY_VAULT_SALT = "vault_salt"
    private const val KEY_VAULT_HASH = "vault_hash"
    private const val KEY_DECOY_SALT = "decoy_salt"
    private const val KEY_DECOY_HASH = "decoy_hash"

    enum class UnlockResult {
        VAULT_UNLOCKED,
        DECOY_UNLOCKED,
        WRONG_PIN
    }

    @Volatile
    var sessionUnlocked: Boolean = false
        private set

    @Volatile
    var sessionDecoyMode: Boolean = false
        private set

    private fun prefs(context: Context): SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun hasVaultPin(context: Context): Boolean =
        !prefs(context).getString(KEY_VAULT_HASH, null).isNullOrEmpty()

    fun hasDecoyPin(context: Context): Boolean =
        !prefs(context).getString(KEY_DECOY_HASH, null).isNullOrEmpty()

    fun hiddenGroupIds(context: Context): Set<Long> =
        prefs(context).getStringSet(KEY_HIDDEN_GROUPS, emptySet())
            .orEmpty()
            .mapNotNull { it.toLongOrNull() }
            .toSet()

    fun isHidden(context: Context, groupId: Long): Boolean = groupId in hiddenGroupIds(context)

    fun setHidden(context: Context, groupId: Long, hidden: Boolean) {
        val next = hiddenGroupIds(context).toMutableSet()
        if (hidden) next.add(groupId) else next.remove(groupId)
        prefs(context).edit().putStringSet(KEY_HIDDEN_GROUPS, next.map { it.toString() }.toSet()).apply()
    }

    fun setVaultPin(context: Context, pin: String): Boolean {
        if (pin.length < 4) return false
        val salt = newSalt()
        prefs(context).edit()
            .putString(KEY_VAULT_SALT, salt)
            .putString(KEY_VAULT_HASH, hash(salt, pin))
            .apply()
        return true
    }

    fun clearVaultPin(context: Context) {
        prefs(context).edit()
            .remove(KEY_VAULT_SALT)
            .remove(KEY_VAULT_HASH)
            .remove(KEY_DECOY_SALT)
            .remove(KEY_DECOY_HASH)
            .apply()
        lock()
    }

    fun setDecoyPin(context: Context, pin: String): Boolean {
        if (pin.length < 4) return false
        val vaultSalt = prefs(context).getString(KEY_VAULT_SALT, null)
        val vaultHash = prefs(context).getString(KEY_VAULT_HASH, null)
        if (!vaultSalt.isNullOrEmpty() && !vaultHash.isNullOrEmpty() && hash(vaultSalt, pin) == vaultHash) {
            return false // decoy PIN must differ from real Vault PIN
        }
        val salt = newSalt()
        prefs(context).edit()
            .putString(KEY_DECOY_SALT, salt)
            .putString(KEY_DECOY_HASH, hash(salt, pin))
            .apply()
        return true
    }

    fun clearDecoyPin(context: Context) {
        prefs(context).edit().remove(KEY_DECOY_SALT).remove(KEY_DECOY_HASH).apply()
    }

    fun verifyAndUnlock(context: Context, pin: String): UnlockResult {
        val sp = prefs(context)
        val vSalt = sp.getString(KEY_VAULT_SALT, null)
        val vHash = sp.getString(KEY_VAULT_HASH, null)
        if (!vSalt.isNullOrEmpty() && !vHash.isNullOrEmpty() && constantEquals(hash(vSalt, pin), vHash)) {
            sessionUnlocked = true
            sessionDecoyMode = false
            return UnlockResult.VAULT_UNLOCKED
        }
        val dSalt = sp.getString(KEY_DECOY_SALT, null)
        val dHash = sp.getString(KEY_DECOY_HASH, null)
        if (!dSalt.isNullOrEmpty() && !dHash.isNullOrEmpty() && constantEquals(hash(dSalt, pin), dHash)) {
            sessionUnlocked = false
            sessionDecoyMode = true
            return UnlockResult.DECOY_UNLOCKED
        }
        return UnlockResult.WRONG_PIN
    }

    fun lock() {
        sessionUnlocked = false
        sessionDecoyMode = false
    }

    private fun newSalt(): String {
        val bytes = ByteArray(16)
        SecureRandom().nextBytes(bytes)
        return Base64.encodeToString(bytes, Base64.NO_WRAP)
    }

    private fun hash(salt: String, pin: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
        digest.update(salt.toByteArray(Charsets.UTF_8))
        digest.update(pin.toByteArray(Charsets.UTF_8))
        return Base64.encodeToString(digest.digest(), Base64.NO_WRAP)
    }

    private fun constantEquals(a: String, b: String): Boolean =
        MessageDigest.isEqual(a.toByteArray(Charsets.UTF_8), b.toByteArray(Charsets.UTF_8))
}
