package com.focusguard.pro.ui

import android.app.AlertDialog
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.text.InputType
import android.view.View
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.app.AppCompatDelegate
import com.focusguard.pro.data.PrefsManager
import com.focusguard.pro.data.UsageTracker
import com.focusguard.pro.databinding.ActivityLockScreenBinding

class LockScreenActivity : AppCompatActivity() {

    private lateinit var binding: ActivityLockScreenBinding
    private lateinit var prefs: PrefsManager
    private val handler = Handler(Looper.getMainLooper())
    private var targetPackage = ""
    private var isTamperGuard = false
    private var isStrictLock = false

    companion object {
        const val EXTRA_PACKAGE_NAME = "extra_pkg"
        const val EXTRA_TAMPER_GUARD = "extra_tamper"
        const val EXTRA_STRICT_LOCK = "extra_strict"
    }

    private val strictTickRunnable = object : Runnable {
        override fun run() {
            if (!isStrictLock) return
            val rem = prefs.getStrictLockRemainingSeconds(targetPackage)
            if (rem <= 0L) {
                prefs.clearStrictLock(targetPackage)
                prefs.grantExtraTimeMillis(targetPackage, 2 * 60 * 60_000L)
                Toast.makeText(this@LockScreenActivity, "Cooldown finished! App unlocked automatically.", Toast.LENGTH_LONG).show()
                finish()
                return
            }
            binding.tvStrictCountdown.text = formatMMSS(rem)
            handler.postDelayed(this, 500L)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        prefs = PrefsManager(this)
        AppCompatDelegate.setDefaultNightMode(
            if (prefs.isDarkTheme()) AppCompatDelegate.MODE_NIGHT_YES else AppCompatDelegate.MODE_NIGHT_NO
        )
        super.onCreate(savedInstanceState)
        binding = ActivityLockScreenBinding.inflate(layoutInflater)
        setContentView(binding.root)

        targetPackage = intent.getStringExtra(EXTRA_PACKAGE_NAME) ?: ""
        isTamperGuard = intent.getBooleanExtra(EXTRA_TAMPER_GUARD, false)
        isStrictLock = intent.getBooleanExtra(EXTRA_STRICT_LOCK, false) ||
            (!isTamperGuard && prefs.isStrictLockActive(targetPackage))

        setupUI()

        binding.btnGoHome.setOnClickListener { goHome() }
        binding.btnOwnerUnlock.setOnClickListener {
            if (!isStrictLock) showOwnerPinDialog()
        }

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                goHome()
            }
        })
    }

    private fun setupUI() {
        if (isTamperGuard) {
            binding.tvLockBadge.text = "TAMPER PROTECTION"
            binding.tvLockTitle.text = "Protected Settings"
            binding.tvLockSubtitle.text = "Only the Owner Master PIN can modify or uninstall FocusGuard Pro."
            binding.layoutStrictCountdown.visibility = View.GONE
            binding.btnOwnerUnlock.visibility = View.VISIBLE
            return
        }

        try {
            val appInfo = packageManager.getApplicationInfo(targetPackage, 0)
            val appName = packageManager.getApplicationLabel(appInfo).toString()
            binding.ivLockedAppIcon.setImageDrawable(packageManager.getApplicationIcon(appInfo))
            binding.tvLockTitle.text = if (isStrictLock) "$appName Strictly Locked" else "$appName Locked"
            val limit = prefs.getAppLimitMinutes(targetPackage)
            val used = UsageTracker.formatDuration(UsageTracker.getTodayUsageSeconds(this, targetPackage))
          binding.tvLockSubtitle.text = if (isStrictLock) {
                "Used $used of ${limit}m limit.\nStrict Auto-Lock ON — cannot be unlocked until timer ends."
            } else {
                "Used $used of your ${limit}m daily limit.\nOnly the Owner Master PIN can unlock this app."
            }
            }
        } catch (_: Exception) {
            binding.tvLockTitle.text = if (isStrictLock) "App Strictly Locked" else "App Locked"
        }

        if (isStrictLock) {
            binding.tvLockBadge.text = "STRICT AUTO-LOCK ACTIVE"
            binding.layoutStrictCountdown.visibility = View.VISIBLE
            binding.btnOwnerUnlock.visibility = View.GONE
            handler.post(strictTickRunnable)
        } else {
            binding.tvLockBadge.text = "TIME LIMIT REACHED"
            binding.layoutStrictCountdown.visibility = View.GONE
            binding.btnOwnerUnlock.visibility = View.VISIBLE
        }
    }

    private fun formatMMSS(totalSec: Long): String {
        val s = totalSec.coerceAtLeast(0L)
        val h = s / 3600L
        val m = (s % 3600L) / 60L
        val sec = s % 60L
        return if (h > 0L) "%d:%02d:%02d".format(h, m, sec) else "%02d:%02d".format(m, sec)
    }

    private fun goHome() {
        val home = Intent(Intent.ACTION_MAIN).apply {
            addCategory(Intent.CATEGORY_HOME)
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
        }
        startActivity(home)
        finish()
    }

    private fun showOwnerPinDialog() {
        val input = EditText(this).apply {
            hint = "Enter Owner Master PIN"
            inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_VARIATION_PASSWORD
        }
        val container = LinearLayout(this).apply {
            setPadding(48, 24, 48, 12)
            addView(input)
        }
        AlertDialog.Builder(this)
            .setTitle("Owner Verification")
            .setView(container)
            .setPositiveButton("Verify") { _, _ ->
                val pin = input.text.toString().trim()
                if (prefs.verifyPin(pin)) {
                    if (isTamperGuard) {
                        prefs.grantAdminSession(120_000L)
                        Toast.makeText(this, "Settings unlocked for 2 minutes", Toast.LENGTH_SHORT).show()
                        finish()
                    } else {
                        showUnlockDurationDialog()
                    }
                } else {
                    Toast.makeText(this, "Wrong Master PIN!", Toast.LENGTH_SHORT).show()
                }
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun showUnlockDurationDialog() {
        val options = arrayOf("+15 Minutes Extra", "+30 Minutes Extra", "Unlock for Today", "Remove App Timer")
        AlertDialog.Builder(this)
            .setTitle("Owner Unlock Options")
            .setItems(options) { _, which ->
                when (which) {
                    0 -> prefs.grantExtraTimeMillis(targetPackage, 15 * 60_000L)
                    1 -> prefs.grantExtraTimeMillis(targetPackage, 30 * 60_000L)
                    2 -> prefs.grantExtraTimeMillis(targetPackage, 12 * 3600_000L)
                    3 -> prefs.setAppLimitMinutes(targetPackage, 0)
                }
                Toast.makeText(this, "Unlocked by Owner", Toast.LENGTH_SHORT).show()
                finish()
            }
            .show()
    }

    override fun onDestroy() {
        handler.removeCallbacks(strictTickRunnable)
        super.onDestroy()
    }
}
