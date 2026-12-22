package com.focusguard.pro.utils

import android.accessibilityservice.AccessibilityServiceInfo
import android.app.AppOpsManager
import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.content.Context
import android.os.Build
import android.os.PowerManager
import android.os.Process
import android.provider.Settings
import android.view.accessibility.AccessibilityManager
import com.focusguard.pro.receiver.GuardDeviceAdminReceiver
import com.focusguard.pro.service.GuardAccessibilityService

object PermissionHelper {

    fun hasUsageAccess(context: Context): Boolean {
        val appOps = context.getSystemService(Context.APP_OPS_SERVICE) as AppOpsManager
        val mode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            appOps.unsafeCheckOpNoThrow(
                AppOpsManager.OPSTR_GET_USAGE_STATS,
                Process.myUid(),
                context.packageName
            )
        } else {
            @Suppress("DEPRECATION")
            appOps.checkOpNoThrow(
                AppOpsManager.OPSTR_GET_USAGE_STATS,
                Process.myUid(),
                context.packageName
            )
        }
        return mode == AppOpsManager.MODE_ALLOWED
    }

    fun hasOverlayPermission(context: Context): Boolean {
        return Settings.canDrawOverlays(context)
    }

    fun isAccessibilityEnabled(context: Context): Boolean {
        val am = context.getSystemService(Context.ACCESSIBILITY_SERVICE) as AccessibilityManager
        val enabled = am.getEnabledAccessibilityServiceList(AccessibilityServiceInfo.FEEDBACK_ALL_MASK)
        val target = ComponentName(context, GuardAccessibilityService::class.java).flattenToString()
        val shortTarget = "${context.packageName}/${GuardAccessibilityService::class.java.name}"
        return enabled.any {
            it.id.equals(target, ignoreCase = true) ||
                it.id.equals(shortTarget, ignoreCase = true) ||
                it.resolveInfo.serviceInfo.name == GuardAccessibilityService::class.java.name
        }
    }

    fun isDeviceAdminActive(context: Context): Boolean {
        val dpm = context.getSystemService(Context.DEVICE_POLICY_SERVICE) as DevicePolicyManager
        val admin = ComponentName(context, GuardDeviceAdminReceiver::class.java)
        return dpm.isAdminActive(admin)
    }

    fun isBatteryOptimizationIgnored(context: Context): Boolean {
        val pm = context.getSystemService(Context.POWER_SERVICE) as PowerManager
        return pm.isIgnoringBatteryOptimizations(context.packageName)
    }

    fun countActivePermissions(context: Context): Int {
        var count = 0
        if (hasUsageAccess(context)) count++
        if (hasOverlayPermission(context)) count++
        if (isAccessibilityEnabled(context)) count++
        if (isDeviceAdminActive(context)) count++
        if (isBatteryOptimizationIgnored(context)) count++
        return count
    }

    fun areCorePermissionsGranted(context: Context): Boolean {
        return hasUsageAccess(context) &&
            hasOverlayPermission(context) &&
            isAccessibilityEnabled(context)
    }
}
