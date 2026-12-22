package com.focusguard.pro.service

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.view.accessibility.AccessibilityEvent
import com.focusguard.pro.data.PrefsManager
import com.focusguard.pro.data.UsageTracker
import com.focusguard.pro.ui.LockScreenActivity
import com.focusguard.pro.utils.SafeApps

class GuardAccessibilityService : AccessibilityService() {

    private lateinit var prefs: PrefsManager
    private var lastCheckTime = 0L

    override fun onServiceConnected() {
        super.onServiceConnected()
        prefs = PrefsManager(this)
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null || event.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return
        if (!::prefs.isInitialized) prefs = PrefsManager(this)

        if (prefs.isPaymentPauseActive()) return

        val pkg = event.packageName?.toString() ?: return
        val cls = event.className?.toString()?.lowercase() ?: ""

        if (pkg == packageName || pkg == "com.android.systemui") return
        if (SafeApps.isPaymentOrEssential(pkg)) return

        val now = System.currentTimeMillis()
        if (now - lastCheckTime < 260L) return
        lastCheckTime = now

        // 1. Strict Anti-Tamper Guard
        if (prefs.isTamperGuardEnabled() && !prefs.isAdminSessionActive()) {
            if (isProtectedSettingsScreen(pkg, cls)) {
                launchLockOverlay(pkg, isTamperGuard = true, isStrict = false)
                return
            }
        }

        // 2. Active Strict Auto-Lock (Zero bypass until cooldown reaches 00:00)
        if (prefs.isStrictLockActive(pkg)) {
            launchLockOverlay(pkg, isTamperGuard = false, isStrict = true)
            return
        }

        // 3. Per-app Daily Timer Enforcement
        val limitMins = prefs.getAppLimitMinutes(pkg)
        if (limitMins > 0 && !prefs.isTemporarilyUnlocked(pkg)) {
            val usedSecs = UsageTracker.getTodayUsageSeconds(this, pkg)
            if (usedSecs >= limitMins * 60L) {
                val isStrictMode = prefs.getAppLockMode(pkg) == PrefsManager.MODE_STRICT
                if (isStrictMode) {
                    prefs.startStrictLock(pkg, prefs.getAppCooldownMinutes(pkg))
                }
                launchLockOverlay(pkg, isTamperGuard = false, isStrict = isStrictMode)
            }
        }
    }

    private fun isProtectedSettingsScreen(pkg: String, cls: String): Boolean {
        if (pkg.contains("packageinstaller") && cls.contains("uninstall")) return true
        if (pkg == "com.android.settings") {
            return cls.contains("deviceadmin") ||
                cls.contains("accessibility") ||
                cls.contains("installedappdetails") ||
                cls.contains("appinfo") ||
                cls.contains("manageapplications") ||
                cls.contains("usageaccess")
        }
        return false
    }

    private fun launchLockOverlay(targetPkg: String, isTamperGuard: Boolean, isStrict: Boolean) {
        val intent = Intent(this, LockScreenActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            putExtra(LockScreenActivity.EXTRA_PACKAGE_NAME, targetPkg)
            putExtra(LockScreenActivity.EXTRA_TAMPER_GUARD, isTamperGuard)
            putExtra(LockScreenActivity.EXTRA_STRICT_LOCK, isStrict)
        }
        startActivity(intent)
    }

    override fun onInterrupt() {}
}
