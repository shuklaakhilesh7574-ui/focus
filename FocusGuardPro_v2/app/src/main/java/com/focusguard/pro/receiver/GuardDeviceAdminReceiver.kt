package com.focusguard.pro.receiver

import android.app.admin.DeviceAdminReceiver
import android.content.Context
import android.content.Intent
import com.focusguard.pro.data.PrefsManager

class GuardDeviceAdminReceiver : DeviceAdminReceiver() {
    override fun onDisableRequested(context: Context, intent: Intent): CharSequence {
        val prefs = PrefsManager(context)
        return if (prefs.isAdminSessionActive()) {
            "Owner session active. Deactivating Device Admin."
        } else {
            "Protected by FocusGuard Pro. Enter your Owner Master PIN inside FocusGuard Pro first."
        }
    }
}
