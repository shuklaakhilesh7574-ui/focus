package com.focusguard.pro.utils

object SafeApps {

    private val PROTECTED_PACKAGES = setOf(
        // Major Indian UPI & Payment Apps
        "com.google.android.apps.nbu.paisa.user",
        "com.phonepe.app",
        "net.one97.paytm",
        "in.org.npci.upiapp",
        "in.amazon.mShop.android.shopping",
        "com.dreamplug.androidapp",
        "com.mobikwik_new",
        "com.freecharge.android",
        "com.whatsapp",
        "com.whatsapp.w4b",
        "com.bharatpe.merchant",
        "com.naviapp",
        "com.super.money",
        "com.slice",
        // Major Indian Banking Apps
        "com.sbi.lotusintouch",
        "com.sbi.SBIFreedomPlus",
        "com.snapwork.hdfc",
        "com.csam.icici.bank.imobile",
        "com.axis.mobile",
        "com.msf.kbank.mobile",
        "com.Version1",
        "com.bankofbaroda.mconnect",
        "com.canarabank.mobility",
        "com.unionbank.ecommerce.mobile.android",
        "com.indusind.mobile",
        "com.idfcfirstbank.optimus",
        // Essential System / Emergency / Daily Utilities
        "com.android.dialer",
        "com.google.android.dialer",
        "com.android.contacts",
        "com.google.android.contacts",
        "com.android.mms",
        "com.google.android.apps.messaging",
        "com.android.emergency",
        "com.android.camera",
        "com.android.camera2",
        "com.google.android.GoogleCamera",
        "com.sec.android.app.camera",
        "com.oppo.camera",
        "com.oneplus.camera",
        "com.android.deskclock",
        "com.google.android.deskclock",
        "com.android.calculator2",
        "com.google.android.calculator"
    )

    fun isPaymentOrEssential(packageName: String): Boolean {
        if (PROTECTED_PACKAGES.contains(packageName)) return true
        val low = packageName.lowercase()
        return low.contains("upi") ||
            low.contains("paytm") ||
            low.contains("phonepe") ||
            low.contains("bhim") ||
            (low.contains("bank") && !low.contains("game")) ||
            low.contains("paisa") ||
            low.contains("dialer") ||
            low.contains("emergency") ||
            low.contains("launcher") ||
            low.contains("inputmethod") ||
            low.contains("keyboard")
    }
}
