package com.focusguard.pro.ui

import android.content.Intent
import android.os.Bundle
import android.view.View
import androidx.appcompat.app.AppCompatActivity
import com.focusguard.pro.data.PrefsManager
import com.focusguard.pro.databinding.ActivityAuthBinding

class AuthActivity : AppCompatActivity() {

    private lateinit var binding: ActivityAuthBinding
    private lateinit var prefs: PrefsManager
    private var isSetupMode = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityAuthBinding.inflate(layoutInflater)
        setContentView(binding.root)

        prefs = PrefsManager(this)
        isSetupMode = !prefs.isPinSet()

        if (isSetupMode) {
            binding.tvAuthTitle.text = "Create Owner Master PIN"
            binding.tvAuthSubtitle.text = "Set a secret 4-6 digit PIN.\nOnly you can unlock or uninstall this app."
            binding.tilConfirmPin.visibility = View.VISIBLE
            binding.btnAuthSubmit.text = "Save PIN & Continue"
        } else {
            binding.tvAuthTitle.text = "Owner Verification"
            binding.tvAuthSubtitle.text = "Enter your Master PIN to manage app timers."
            binding.tilConfirmPin.visibility = View.GONE
            binding.btnAuthSubmit.text = "Unlock Dashboard"
        }

        binding.btnAuthSubmit.setOnClickListener { handleAuth() }
    }

    private fun handleAuth() {
        val pin = binding.etPin.text?.toString()?.trim() ?: ""
        binding.tvPinError.visibility = View.GONE

        if (pin.length < 4) {
            showError("PIN must be at least 4 digits.")
            return
        }

        if (isSetupMode) {
            val confirm = binding.etConfirmPin.text?.toString()?.trim() ?: ""
            if (pin != confirm) {
                showError("PINs do not match.")
                return
            }
            prefs.setOwnerPin(pin)
            openMain()
        } else {
            if (prefs.verifyPin(pin)) {
                openMain()
            } else {
                showError("Incorrect Master PIN.")
            }
        }
    }

    private fun showError(msg: String) {
        binding.tvPinError.text = msg
        binding.tvPinError.visibility = View.VISIBLE
    }

    private fun openMain() {
        startActivity(Intent(this, MainActivity::class.java))
        finish()
    }
}
