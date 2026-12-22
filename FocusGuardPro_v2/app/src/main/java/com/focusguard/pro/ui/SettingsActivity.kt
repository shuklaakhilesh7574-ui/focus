package com.focusguard.pro.ui

import android.app.AlertDialog
import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import android.text.InputType
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.app.AppCompatDelegate
import com.focusguard.pro.data.PrefsManager
import com.focusguard.pro.databinding.ActivitySettingsBinding

class SettingsActivity : AppCompatActivity() {

    private lateinit var binding: ActivitySettingsBinding
    private lateinit var prefs: PrefsManager
    private var suppressSwitchEvent = false

    override fun onCreate(savedInstanceState: Bundle?) {
        prefs = PrefsManager(this)
        AppCompatDelegate.setDefaultNightMode(
            if (prefs.isDarkTheme()) AppCompatDelegate.MODE_NIGHT_YES else AppCompatDelegate.MODE_NIGHT_NO
        )
        super.onCreate(savedInstanceState)
        binding = ActivitySettingsBinding.inflate(layoutInflater)
        setContentView(binding.root)

        binding.btnSettingsBack.setOnClickListener { finish() }

        suppressSwitchEvent = true
        binding.switchTamperGuard.isChecked = prefs.isTamperGuardEnabled()
        binding.switchDarkTheme.isChecked = prefs.isDarkTheme()
        suppressSwitchEvent = false

        binding.switchDarkTheme.setOnCheckedChangeListener { _, isDark ->
            if (suppressSwitchEvent) return@setOnCheckedChangeListener
            prefs.setDarkTheme(isDark)
            AppCompatDelegate.setDefaultNightMode(
                if (isDark) AppCompatDelegate.MODE_NIGHT_YES else AppCompatDelegate.MODE_NIGHT_NO
            )
            Toast.makeText(this, if (isDark) "Ocean Dark Gloss ON" else "Pearl White Gloss ON", Toast.LENGTH_SHORT).show()
        }

        binding.switchTamperGuard.setOnCheckedChangeListener { _, isChecked ->
            if (suppressSwitchEvent) return@setOnCheckedChangeListener
            if (!isChecked) {
                verifyPin("Enter Owner PIN to disable Guard") { ok ->
                    if (ok) {
                        prefs.setTamperGuardEnabled(false)
                        Toast.makeText(this, "Anti-Tamper Guard disabled", Toast.LENGTH_SHORT).show()
                    } else {
                        suppressSwitchEvent = true
                        binding.switchTamperGuard.isChecked = true
                        suppressSwitchEvent = false
                    }
                }
            } else {
                prefs.setTamperGuardEnabled(true)
                Toast.makeText(this, "Anti-Tamper Guard ON", Toast.LENGTH_SHORT).show()
            }
        }

        binding.btnPaymentPauseSettings.setOnClickListener {
            verifyPin("Enter Owner PIN for Payment Mode") { ok ->
                if (ok) {
                    prefs.startPaymentSafePause(300_000L)
                    prefs.grantAdminSession(120_000L)
                    Toast.makeText(this, "Paused for 5 min for UPI payment", Toast.LENGTH_LONG).show()
                    startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
                }
            }
        }

        binding.btnOpenPermissions.setOnClickListener {
            startActivity(Intent(this, PermissionsActivity::class.java))
        }

        binding.btnUnlockAdminWindow.setOnClickListener {
            verifyPin("Enter Owner PIN to allow Uninstall") { ok ->
                if (ok) {
                    prefs.grantAdminSession(120_000L)
                    Toast.makeText(this, "Settings & Uninstall allowed for 2 minutes", Toast.LENGTH_LONG).show()
                }
            }
        }

        binding.btnChangePin.setOnClickListener {
            verifyPin("Enter Current Master PIN") { ok ->
                if (ok) showChangePinDialog()
            }
        }
    }

    private fun verifyPin(title: String, callback: (Boolean) -> Unit) {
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
            .setCancelable(false)
            .setPositiveButton("Verify") { _, _ ->
                val ok = prefs.verifyPin(input.text.toString().trim())
                if (!ok) Toast.makeText(this, "Incorrect Master PIN!", Toast.LENGTH_SHORT).show()
                callback(ok)
            }
            .setNegativeButton("Cancel") { _, _ -> callback(false) }
            .show()
    }

    private fun showChangePinDialog() {
        val input = EditText(this).apply {
            hint = "New Master PIN (4-6 digits)"
            inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_VARIATION_PASSWORD
        }
        val container = LinearLayout(this).apply {
            setPadding(48, 24, 48, 12)
            addView(input)
        }
        AlertDialog.Builder(this)
            .setTitle("Set New Master PIN")
            .setView(container)
            .setPositiveButton("Update") { _, _ ->
                val pin = input.text.toString().trim()
                if (pin.length >= 4) {
                    prefs.setOwnerPin(pin)
                    Toast.makeText(this, "Master PIN updated!", Toast.LENGTH_SHORT).show()
                } else {
                    Toast.makeText(this, "PIN must be at least 4 digits", Toast.LENGTH_SHORT).show()
                }
            }
            .setNegativeButton("Cancel", null)
            .show()
    }
}
