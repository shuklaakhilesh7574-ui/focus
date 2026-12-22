package com.focusguard.pro.ui

import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import com.focusguard.pro.R
import com.focusguard.pro.databinding.ActivityPermissionsBinding
import com.focusguard.pro.receiver.GuardDeviceAdminReceiver
import com.focusguard.pro.utils.PermissionHelper
import com.google.android.material.button.MaterialButton

class PermissionsActivity : AppCompatActivity() {

    private lateinit var binding: ActivityPermissionsBinding

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityPermissionsBinding.inflate(layoutInflater)
        setContentView(binding.root)

        binding.btnPermBack.setOnClickListener { finish() }
        binding.btnPermDone.setOnClickListener { finish() }

        binding.btnPermUsage.setOnClickListener {
            startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS))
        }
        binding.btnPermOverlay.setOnClickListener {
            startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")))
        }
        binding.btnPermAccessibility.setOnClickListener {
            startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
        }
        binding.btnPermAdmin.setOnClickListener {
            val comp = ComponentName(this, GuardDeviceAdminReceiver::class.java)
            val intent = Intent(DevicePolicyManager.ACTION_ADD_DEVICE_ADMIN).apply {
                putExtra(DevicePolicyManager.EXTRA_DEVICE_ADMIN, comp)
                putExtra(DevicePolicyManager.EXTRA_ADD_EXPLANATION, "Prevents unauthorized uninstall of FocusGuard Pro.")
            }
            startActivity(intent)
        }
        binding.btnPermBattery.setOnClickListener {
            startActivity(Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:$packageName")))
        }
    }

    override fun onResume() {
        super.onResume()
        refreshStatuses()
    }

    private fun refreshStatuses() {
        val count = PermissionHelper.countActivePermissions(this)
        binding.pbPermissions.progress = count
        binding.tvPermProgressLabel.text = "$count of 5 protections active"

        setRow(binding.btnPermUsage, PermissionHelper.hasUsageAccess(this), "Grant")
        setRow(binding.btnPermOverlay, PermissionHelper.hasOverlayPermission(this), "Grant")
        setRow(binding.btnPermAccessibility, PermissionHelper.isAccessibilityEnabled(this), "Enable")
        setRow(binding.btnPermAdmin, PermissionHelper.isDeviceAdminActive(this), "Activate")
        setRow(binding.btnPermBattery, PermissionHelper.isBatteryOptimizationIgnored(this), "Allow")
    }

    private fun setRow(btn: MaterialButton, ok: Boolean, actionLabel: String) {
        if (ok) {
            btn.text = "Active"
            btn.setBackgroundColor(ContextCompat.getColor(this, R.color.accent_emerald))
        } else {
            btn.text = actionLabel
            btn.setBackgroundColor(ContextCompat.getColor(this, R.color.accent_indigo))
        }
    }
}
