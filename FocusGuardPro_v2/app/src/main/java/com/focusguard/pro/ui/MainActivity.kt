package com.focusguard.pro.ui

import android.app.AlertDialog
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.text.Editable
import android.text.InputType
import android.text.TextWatcher
import android.view.View
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.LinearLayoutManager
import com.focusguard.pro.R
import com.focusguard.pro.data.PrefsManager
import com.focusguard.pro.data.UsageTracker
import com.focusguard.pro.databinding.ActivityMainBinding
import com.focusguard.pro.service.MonitorService
import com.focusguard.pro.utils.PermissionHelper
import com.focusguard.pro.utils.SafeApps

class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding
    private lateinit var prefs: PrefsManager
    private lateinit var adapter: AppAdapter
    private var allApps: List<AppItem> = emptyList()
    private var currentFilter = 0 // 0=All, 1=Timed, 2=Locked, 3=UPI Safe

    override fun onCreate(savedInstanceState: Bundle?) {
        prefs = PrefsManager(this)
        AppCompatDelegate.setDefaultNightMode(
            if (prefs.isDarkTheme()) AppCompatDelegate.MODE_NIGHT_YES else AppCompatDelegate.MODE_NIGHT_NO
        )
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        adapter = AppAdapter(emptyList()) { app -> handleAppClick(app) }
        binding.rvApps.layoutManager = LinearLayoutManager(this)
        binding.rvApps.adapter = adapter

        binding.btnFixPermissions.setOnClickListener {
            startActivity(Intent(this, PermissionsActivity::class.java))
        }
        binding.btnSettings.setOnClickListener {
            startActivity(Intent(this, SettingsActivity::class.java))
        }
        binding.btnPaymentMode.setOnClickListener { handlePaymentModeTap() }

        binding.etSearchApps.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) { applyFilter() }
            override fun afterTextChanged(s: Editable?) {}
        })

        binding.chipGroupFilter.setOnCheckedStateChangeListener { _, checkedIds ->
            currentFilter = when (checkedIds.firstOrNull()) {
                R.id.chipTimed -> 1
                R.id.chipLocked -> 2
                R.id.chipSafe -> 3
                else -> 0
            }
            applyFilter()
        }

        startMonitorService()
    }

    override fun onResume() {
        super.onResume()
        updatePermissionBanner()
        updatePaymentModeButton()
        loadApps()
    }

    private fun startMonitorService() {
        val intent = Intent(this, MonitorService::class.java)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            startForegroundService(intent)
        } else {
            startService(intent)
        }
    }

    private fun updatePaymentModeButton() {
        if (prefs.isPaymentPauseActive()) {
            val mins = (prefs.getPaymentPauseRemainingSeconds() / 60L) + 1L
            binding.btnPaymentMode.text = "Resume (${mins}m)"
            binding.tvPaymentHint.text = "Payments paused"
        } else {
            binding.btnPaymentMode.text = "Pay Mode"
            binding.tvPaymentHint.text = "GPay / PhonePe safe"
        }
    }

    private fun handlePaymentModeTap() {
        if (prefs.isPaymentPauseActive()) {
            prefs.endPaymentSafePause()
            updatePaymentModeButton()
            Toast.makeText(this, "Protection resumed!", Toast.LENGTH_SHORT).show()
            return
        }
        verifyPinAction("Enter Owner PIN for Payment Mode") {
            prefs.startPaymentSafePause(300_000L)
            updatePaymentModeButton()
            AlertDialog.Builder(this)
                .setTitle("Payment Safe Mode Active (5 Min)")
                .setMessage("Blocking is paused for 5 minutes. If your bank app still asks to turn off Accessibility, tap Open Accessibility below.")
                .setPositiveButton("Open Accessibility") { _, _ ->
                    prefs.grantAdminSession(120_000L)
                    startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
                }
                .setNegativeButton("Done", null)
                .show()
        }
    }

    private fun updatePermissionBanner() {
        val activeCount = PermissionHelper.countActivePermissions(this)
        val ready = PermissionHelper.areCorePermissionsGranted(this)
        binding.cardPermissionWarning.visibility = if (ready) View.GONE else View.VISIBLE
        binding.tvPermWarnTitle.text = "Setup Incomplete ($activeCount/5 Active)"

        if (ready) {
            binding.tvStatusBadge.text = "ACTIVE"
            binding.tvStatusBadge.setBackgroundResource(R.drawable.bg_pill_emerald)
            binding.tvStatusBadge.setTextColor(ContextCompat.getColor(this, R.color.accent_emerald))
        } else {
            binding.tvStatusBadge.text = "SETUP $activeCount/5"
            binding.tvStatusBadge.setBackgroundResource(R.drawable.bg_pill_amber)
            binding.tvStatusBadge.setTextColor(ContextCompat.getColor(this, R.color.accent_amber))
        }
    }

    private fun loadApps() {
        val pm = packageManager
        val launchIntent = Intent(Intent.ACTION_MAIN, null).apply {
            addCategory(Intent.CATEGORY_LAUNCHER)
        }
        val resolveInfos = pm.queryIntentActivities(launchIntent, PackageManager.MATCH_ALL)
        val usageMap = if (PermissionHelper.hasUsageAccess(this)) {
            UsageTracker.getAllTodayUsageSeconds(this)
        } else {
            emptyMap()
        }

        val items = resolveInfos
            .map { it.activityInfo.applicationInfo }
            .distinctBy { it.packageName }
            .filter { it.packageName != packageName }
            .map { appInfo ->
                val pkg = appInfo.packageName
                val name = pm.getApplicationLabel(appInfo).toString()
                val icon = pm.getApplicationIcon(appInfo)
                val usedSecs = usageMap[pkg] ?: 0L
                val isSafe = SafeApps.isPaymentOrEssential(pkg)
                val limitMins = if (isSafe) 0 else prefs.getAppLimitMinutes(pkg)
                val lockMode = prefs.getAppLockMode(pkg)
                val cooldownMins = prefs.getAppCooldownMinutes(pkg)
                val strictActive = !isSafe && prefs.isStrictLockActive(pkg)
                val strictRem = if (strictActive) prefs.getStrictLockRemainingSeconds(pkg) else 0L
                val locked = strictActive || (limitMins > 0 && usedSecs >= limitMins * 60L && !prefs.isTemporarilyUnlocked(pkg))
                AppItem(pkg, name, icon, usedSecs, limitMins, lockMode, cooldownMins, strictRem, locked, isSafe)
            }
            .sortedWith(
                compareByDescending<AppItem> { it.isLockedNow }
                    .thenByDescending { it.limitMinutes > 0 }
                    .thenByDescending { it.usedSecondsToday }
            )

        allApps = items
        val timedCount = items.count { it.limitMinutes > 0 }
        val totalSecs = usageMap.values.sum()
        binding.tvTotalScreenTime.text = UsageTracker.formatDuration(totalSecs)
        binding.tvSubtitleStats.text = "$timedCount timed app(s) • ${items.size} installed"
        applyFilter()
    }

    private fun applyFilter() {
        val query = binding.etSearchApps.text?.toString()?.trim()?.lowercase() ?: ""
        val filtered = allApps.filter { app ->
            val matchesQuery = query.isEmpty() || app.appName.lowercase().contains(query)
            val matchesChip = when (currentFilter) {
                1 -> app.limitMinutes > 0
                2 -> app.isLockedNow
                3 -> app.isUpiSafe
                else -> true
            }
            matchesQuery && matchesChip
        }
        adapter.updateList(filtered)
    }

    private fun handleAppClick(app: AppItem) {
        if (app.isUpiSafe) {
            AlertDialog.Builder(this)
                .setTitle("${app.appName} is Protected")
                .setMessage("UPI, banking, camera, calling, and emergency apps are automatically whitelisted so FocusGuard Pro never disturbs them.")
                .setPositiveButton("OK", null)
                .show()
            return
        }
        if (prefs.isStrictLockActive(app.packageName)) {
            val intent = Intent(this, LockScreenActivity::class.java).apply {
                putExtra(LockScreenActivity.EXTRA_PACKAGE_NAME, app.packageName)
                putExtra(LockScreenActivity.EXTRA_STRICT_LOCK, true)
            }
            startActivity(intent)
            return
        }
        showSetTimerDialog(app)
    }

    private fun showSetTimerDialog(app: AppItem) {
        val options = arrayOf("4 Minutes (Quick Test)", "10 Minutes", "15 Minutes", "20 Minutes", "30 Minutes", "45 Minutes", "1 Hour", "Custom Minutes...", "Remove Timer")
        val values = intArrayOf(4, 10, 15, 20, 30, 45, 60, -1, 0)

        AlertDialog.Builder(this)
            .setTitle("Use Timer: ${app.appName}")
            .setItems(options) { _, which ->
                val valMin = values[which]
                when (valMin) {
                    0 -> {
                        prefs.setAppLimitMinutes(app.packageName, 0)
                        Toast.makeText(this, "Timer removed for ${app.appName}", Toast.LENGTH_SHORT).show()
                        loadApps()
                    }
                    -1 -> showCustomMinutesDialog(app)
                    else -> showChooseLockModeDialog(app, valMin)
                }
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun showCustomMinutesDialog(app: AppItem) {
        val input = EditText(this).apply {
            hint = "Enter minutes (e.g. 20)"
            inputType = InputType.TYPE_CLASS_NUMBER
            if (app.limitMinutes > 0) setText(app.limitMinutes.toString())
        }
        val container = LinearLayout(this).apply {
            setPadding(48, 24, 48, 12)
            addView(input)
        }
        AlertDialog.Builder(this)
            .setTitle("Custom Use Timer (Minutes)")
            .setView(container)
            .setPositiveButton("Next") { _, _ ->
                val mins = input.text.toString().toIntOrNull() ?: 0
                if (mins > 0) {
                    showChooseLockModeDialog(app, mins)
                }
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun showChooseLockModeDialog(app: AppItem, limitMins: Int) {
        val modes = arrayOf(
            "Option 1: Owner PIN Lock (PIN se khulega)",
            "Option 2: Strict Auto-Lock (Timer ke baad kisi se na khule)"
        )
        AlertDialog.Builder(this)
            .setTitle("Select Lock Mode (${limitMins}m)")
            .setItems(modes) { _, which ->
                if (which == 0) {
                    prefs.setAppLimitMinutes(app.packageName, limitMins)
                    prefs.setAppLockMode(app.packageName, PrefsManager.MODE_PIN)
                    Toast.makeText(this, "${app.appName}: ${limitMins}m • PIN Lock ON", Toast.LENGTH_SHORT).show()
                    loadApps()
                } else {
                    showCooldownPickerDialog(app, limitMins)
                }
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun showCooldownPickerDialog(app: AppItem, limitMins: Int) {
        val options = arrayOf(
            "4 Minutes Lock",
            "10 Minutes Lock",
            "20 Minutes Lock",
            "30 Minutes Lock",
            "1 Hour Lock",
            "Same as Timer (${limitMins}m)",
            "Custom Lock Minutes..."
        )
        val values = intArrayOf(4, 10, 20, 30, 60, limitMins, -1)

        AlertDialog.Builder(this)
            .setTitle("Kitni der band rahega? (Auto-Unlock)")
            .setItems(options) { _, which ->
                val cd = values[which]
                if (cd == -1) {
                    showCustomCooldownDialog(app, limitMins)
                } else {
                    prefs.setAppLimitMinutes(app.packageName, limitMins)
                    prefs.setAppLockMode(app.packageName, PrefsManager.MODE_STRICT)
                    prefs.setAppCooldownMinutes(app.packageName, cd)
                    Toast.makeText(this, "${app.appName}: ${limitMins}m use → ${cd}m STRICT LOCK!", Toast.LENGTH_LONG).show()
                    loadApps()
                }
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun showCustomCooldownDialog(app: AppItem, limitMins: Int) {
        val input = EditText(this).apply {
            hint = "Lock minutes (e.g. 30)"
            inputType = InputType.TYPE_CLASS_NUMBER
        }
        val container = LinearLayout(this).apply {
            setPadding(48, 24, 48, 12)
            addView(input)
        }
        AlertDialog.Builder(this)
            .setTitle("Custom Strict Lock Duration (Min)")
            .setView(container)
            .setPositiveButton("Save") { _, _ ->
                val cd = (input.text.toString().toIntOrNull() ?: limitMins).coerceIn(1, 720)
                prefs.setAppLimitMinutes(app.packageName, limitMins)
                prefs.setAppLockMode(app.packageName, PrefsManager.MODE_STRICT)
                prefs.setAppCooldownMinutes(app.packageName, cd)
                Toast.makeText(this, "${app.appName}: ${limitMins}m use → ${cd}m STRICT LOCK!", Toast.LENGTH_LONG).show()
                loadApps()
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun verifyPinAction(title: String, onSuccess: () -> Unit) {
        val input = EditText(this).apply {
            hint = "Owner Master PIN"
            inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_VARIATION_PASSWORD
        }
        val container = LinearLayout(this).apply {
            setPadding(48, 24, 48, 12)
            addView(input)
        }
        AlertDialog.Builder(this)
            .setTitle(title)
            .setView(container)
            .setPositiveButton("Verify") { _, _ ->
                if (prefs.verifyPin(input.text.toString().trim())) {
                    onSuccess()
                } else {
                    Toast.makeText(this, "Incorrect Master PIN!", Toast.LENGTH_SHORT).show()
                }
            }
            .setNegativeButton("Cancel", null)
            .show()
    }
}
