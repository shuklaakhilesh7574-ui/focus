package com.focusguard.pro.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import androidx.core.app.NotificationCompat
import com.focusguard.pro.R
import com.focusguard.pro.data.PrefsManager
import com.focusguard.pro.data.UsageTracker
import com.focusguard.pro.ui.AuthActivity
import com.focusguard.pro.ui.LockScreenActivity
import com.focusguard.pro.utils.PermissionHelper
import com.focusguard.pro.utils.SafeApps

class MonitorService : Service() {

    private val handler = Handler(Looper.getMainLooper())
    private lateinit var prefs: PrefsManager

    companion object {
        private const val CHANNEL_ID = "focusguard_monitor_channel"
        private const val NOTIF_ID = 1001
        private const val POLL_INTERVAL_MS = 1400L
    }

    private val checkRunnable = object : Runnable {
        override fun run() {
            checkForegroundApp()
            handler.postDelayed(this, POLL_INTERVAL_MS)
        }
    }

    override fun onCreate() {
        super.onCreate()
        prefs = PrefsManager(this)
        createNotificationChannel()
        startForeground(NOTIF_ID, buildNotification())
        handler.post(checkRunnable)
    }

    private fun checkForegroundApp() {
        if (prefs.isPaymentPauseActive()) return
        if (!PermissionHelper.hasUsageAccess(this)) return

        val fgPkg = UsageTracker.getForegroundPackage(this) ?: return
        if (fgPkg == packageName || fgPkg == "com.android.systemui") return
        if (SafeApps.isPaymentOrEssential(fgPkg)) return

        // 1. Active Strict Auto-Lock (Cannot be bypassed until countdown finishes!)
        if (prefs.isStrictLockActive(fgPkg)) {
            launchLockScreen(fgPkg, isTamper = false, isStrict = true)
            return
        }

        // 2. Daily Timer Enforcement
        val limitMins = prefs.getAppLimitMinutes(fgPkg)
        if (limitMins > 0 && !prefs.isTemporarilyUnlocked(fgPkg)) {
            val usedSecs = UsageTracker.getTodayUsageSeconds(this, fgPkg)
            if (usedSecs >= limitMins * 60L) {
                val isStrictMode = prefs.getAppLockMode(fgPkg) == PrefsManager.MODE_STRICT
                if (isStrictMode) {
                    prefs.startStrictLock(fgPkg, prefs.getAppCooldownMinutes(fgPkg))
                }
                launchLockScreen(fgPkg, isTamper = false, isStrict = isStrictMode)
            }
        }
    }

    private fun launchLockScreen(pkg: String, isTamper: Boolean, isStrict: Boolean) {
        val intent = Intent(this, LockScreenActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            putExtra(LockScreenActivity.EXTRA_PACKAGE_NAME, pkg)
            putExtra(LockScreenActivity.EXTRA_TAMPER_GUARD, isTamper)
            putExtra(LockScreenActivity.EXTRA_STRICT_LOCK, isStrict)
        }
        startActivity(intent)
    }

    private fun buildNotification(): Notification {
        val openIntent = Intent(this, AuthActivity::class.java)
        val pending = PendingIntent.getActivity(
            this, 0, openIntent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val timedCount = prefs.getAllTimedPackages().size
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("FocusGuard Pro Active")
            .setContentText("Monitoring $timedCount timed app(s) • UPI & Phone Safe")
            .setSmallIcon(R.drawable.ic_shield_lock)
            .setContentIntent(pending)
            .setOngoing(true)
            .setSilent(true)
            .build()
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = getSystemService(NotificationManager::class.java)
            val channel = NotificationChannel(
                CHANNEL_ID,
                "FocusGuard Protection Service",
                NotificationManager.IMPORTANCE_LOW
            )
            nm.createNotificationChannel(channel)
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int = START_STICKY

    override fun onDestroy() {
        handler.removeCallbacks(checkRunnable)
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null
}
