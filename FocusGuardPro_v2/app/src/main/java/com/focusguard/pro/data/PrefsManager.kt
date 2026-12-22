package com.focusguard.pro.data

import android.content.Context
import android.content.SharedPreferences
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64

class PrefsManager(context: Context) {

    private val prefs: SharedPreferences =
        context.getSharedPreferences("focusguard_secure_prefs", Context.MODE_PRIVATE)

    companion object {
        const val MODE_PIN = "pin"
        const val MODE_STRICT = "strict"

        private const val KEY_PIN_HASH = "owner_pin_hash"
        private const val KEY_PIN_SALT = "owner_pin_salt"
        private const val KEY_TAMPER_GUARD = "tamper_guard_enabled"
        private const val KEY_ADMIN_SESSION_UNTIL = "admin_session_until"
        private const val KEY_PAYMENT_PAUSE_UNTIL = "payment_pause_until"
        private const val KEY_DARK_THEME = "dark_theme_enabled"

        private const val PREFIX_LIMIT = "limit_min_"
        private const val PREFIX_UNLOCK_UNTIL = "unlock_until_"
        private const val PREFIX_LOCK_MODE = "lock_mode_"
        private const val PREFIX_COOLDOWN_MIN = "cooldown_min_"
        private const val PREFIX_STRICT_UNTIL = "strict_until_"
    }

    fun isPinSet(): Boolean = !prefs.getString(KEY_PIN_HASH, null).isNullOrEmpty()

    fun setOwnerPin(pin: String) {
        val saltBytes = ByteArray(16)
        SecureRandom().nextBytes(saltBytes)
        val salt = Base64.getEncoder().encodeToString(saltBytes)
        val hash = hashPin(pin, salt)
        prefs.edit()
            .putString(KEY_PIN_SALT, salt)
            .putString(KEY_PIN_HASH, hash)
            .apply()
    }

    fun verifyPin(pin: String): Boolean {
        val salt = prefs.getString(KEY_PIN_SALT, null) ?: return false
        val savedHash = prefs.getString(KEY_PIN_HASH, null) ?: return false
        return hashPin(pin, salt) == savedHash
    }

    private fun hashPin(pin: String, salt: String): String {
        val md = MessageDigest.getInstance("SHA-256")
        val bytes = md.digest("$salt:$pin".toByteArray(Charsets.UTF_8))
        return bytes.joinToString("") { "%02x".format(it) }
    }

    // Theme (Ocean Dark Gloss default / Pearl White Gloss)
    fun isDarkTheme(): Boolean = prefs.getBoolean(KEY_DARK_THEME, true)

    fun setDarkTheme(isDark: Boolean) {
        prefs.edit().putBoolean(KEY_DARK_THEME, isDark).apply()
    }

    fun setAppLimitMinutes(packageName: String, minutes: Int) {
        if (minutes <= 0) {
            prefs.edit()
                .remove(PREFIX_LIMIT + packageName)
                .remove(PREFIX_UNLOCK_UNTIL + packageName)
                .remove(PREFIX_LOCK_MODE + packageName)
                .remove(PREFIX_COOLDOWN_MIN + packageName)
                .remove(PREFIX_STRICT_UNTIL + packageName)
                .apply()
        } else {
            prefs.edit()
                .putInt(PREFIX_LIMIT + packageName, minutes)
                .remove(PREFIX_UNLOCK_UNTIL + packageName)
                .apply()
        }
    }

    fun getAppLimitMinutes(packageName: String): Int {
        return prefs.getInt(PREFIX_LIMIT + packageName, 0)
    }

    fun setAppLockMode(packageName: String, mode: String) {
        val safeMode = if (mode == MODE_STRICT) MODE_STRICT else MODE_PIN
        prefs.edit().putString(PREFIX_LOCK_MODE + packageName, safeMode).apply()
    }

    fun getAppLockMode(packageName: String): String {
        return prefs.getString(PREFIX_LOCK_MODE + packageName, MODE_PIN) ?: MODE_PIN
    }

    fun setAppCooldownMinutes(packageName: String, minutes: Int) {
        val clamped = minutes.coerceIn(1, 720)
        prefs.edit().putInt(PREFIX_COOLDOWN_MIN + packageName, clamped).apply()
    }

    fun getAppCooldownMinutes(packageName: String): Int {
        val fallback = getAppLimitMinutes(packageName).coerceAtLeast(15)
        return prefs.getInt(PREFIX_COOLDOWN_MIN + packageName, fallback).coerceAtLeast(1)
    }

    fun startStrictLock(packageName: String, cooldownMinutes: Int) {
        val until = System.currentTimeMillis() + cooldownMinutes.coerceAtLeast(1) * 60_000L
        prefs.edit().putLong(PREFIX_STRICT_UNTIL + packageName, until).apply()
    }

    fun clearStrictLock(packageName: String) {
        prefs.edit().remove(PREFIX_STRICT_UNTIL + packageName).apply()
    }

    fun isStrictLockActive(packageName: String): Boolean {
        val until = prefs.getLong(PREFIX_STRICT_UNTIL + packageName, 0L)
        if (until <= 0L) return false
        if (System.currentTimeMillis() >= until) {
            clearStrictLock(packageName)
            // Grant a fresh session after cooldown expires so it doesn't instantly re-lock
            grantExtraTimeMillis(packageName, 2 * 60 * 60_000L)
            return false
        }
        return true
    }

    fun getStrictLockRemainingSeconds(packageName: String): Long {
        val until = prefs.getLong(PREFIX_STRICT_UNTIL + packageName, 0L)
        val remMs = until - System.currentTimeMillis()
        return if (remMs > 0L) (remMs + 999L) / 1000L else 0L
    }

    fun getAllTimedPackages(): Map<String, Int> {
        val map = mutableMapOf<String, Int>()
        for ((k, v) in prefs.all) {
            if (k.startsWith(PREFIX_LIMIT) && v is Int && v > 0) {
                map[k.removePrefix(PREFIX_LIMIT)] = v
            }
        }
        return map
    }

    fun grantExtraTimeMillis(packageName: String, durationMillis: Long) {
        val until = System.currentTimeMillis() + durationMillis
        prefs.edit().putLong(PREFIX_UNLOCK_UNTIL + packageName, until).apply()
    }

    fun isTemporarilyUnlocked(packageName: String): Boolean {
        val until = prefs.getLong(PREFIX_UNLOCK_UNTIL + packageName, 0L)
        return System.currentTimeMillis() < until
    }

    fun isTamperGuardEnabled(): Boolean = prefs.getBoolean(KEY_TAMPER_GUARD, true)

    fun setTamperGuardEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_TAMPER_GUARD, enabled).apply()
    }

    fun grantAdminSession(durationMillis: Long = 120_000L) {
        prefs.edit().putLong(KEY_ADMIN_SESSION_UNTIL, System.currentTimeMillis() + durationMillis).apply()
    }

    fun isAdminSessionActive(): Boolean {
        return System.currentTimeMillis() < prefs.getLong(KEY_ADMIN_SESSION_UNTIL, 0L)
    }

    fun startPaymentSafePause(durationMillis: Long = 300_000L) {
        val until = System.currentTimeMillis() + durationMillis
        prefs.edit().putLong(KEY_PAYMENT_PAUSE_UNTIL, until).apply()
    }

    fun endPaymentSafePause() {
        prefs.edit().remove(KEY_PAYMENT_PAUSE_UNTIL).apply()
    }

    fun isPaymentPauseActive(): Boolean {
        return System.currentTimeMillis() < prefs.getLong(KEY_PAYMENT_PAUSE_UNTIL, 0L)
    }

    fun getPaymentPauseRemainingSeconds(): Long {
        val rem = (prefs.getLong(KEY_PAYMENT_PAUSE_UNTIL, 0L) - System.currentTimeMillis()) / 1000L
        return rem.coerceAtLeast(0L)
    }
}
