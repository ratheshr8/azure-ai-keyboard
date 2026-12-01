package com.azureaikeyboard.ui

import android.Manifest
import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.provider.Settings
import android.view.View
import android.view.inputmethod.InputMethodManager
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.azureaikeyboard.R
import com.azureaikeyboard.data.CrashReporter
import com.azureaikeyboard.databinding.ActivitySetupBinding

class SetupActivity : AppCompatActivity() {

    private var binding: ActivitySetupBinding? = null

    private val micPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        val message = if (granted) {
            "Microphone ready for Tamil voice input"
        } else {
            "Microphone permission is needed for Tamil → English"
        }
        Toast.makeText(this, message, Toast.LENGTH_SHORT).show()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        try {
            super.onCreate(savedInstanceState)
            val inflated = ActivitySetupBinding.inflate(layoutInflater)
            binding = inflated
            setContentView(inflated.root)
            setupUi(inflated)
            showLastCrashIfAny(inflated)
        } catch (t: Throwable) {
            CrashReporter.record(applicationContext, t)
            showFatalFallback(t)
        }
    }

    override fun onResume() {
        super.onResume()
        binding?.let { showLastCrashIfAny(it) }
    }

    private fun showLastCrashIfAny(binding: ActivitySetupBinding) {
        val crash = CrashReporter.consumeLast(this) ?: return
        // Re-show under subtitle by toast + temporary banner via Toast only if no banner view.
        Toast.makeText(this, "Last crash:\n${crash.take(300)}", Toast.LENGTH_LONG).show()
        // Prefer an on-screen note so the user can screenshot it.
        runCatching {
            val parent = binding.root.getChildAt(0) as? LinearLayout ?: return
            val existing = parent.findViewWithTag<View>("crash_banner")
            if (existing != null) parent.removeView(existing)
            val banner = TextView(this).apply {
                tag = "crash_banner"
                text = "Previous crash (tap Azure settings again after update):\n${crash.take(800)}"
                setTextColor(Color.parseColor("#B91C1C"))
                setBackgroundColor(Color.parseColor("#FEE2E2"))
                setPadding(24, 24, 24, 24)
                textSize = 12f
            }
            parent.addView(banner, 1)
        }
    }

    private fun showFatalFallback(t: Throwable) {
        val message = "Setup could not open:\n${t.javaClass.simpleName}: ${t.message}"
        val text = TextView(this).apply {
            this.text = message
            setPadding(48, 48, 48, 48)
            setTextColor(0xFFB91C1C.toInt())
            textSize = 15f
        }
        setContentView(
            LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setBackgroundColor(0xFFF8FAFC.toInt())
                addView(text)
            }
        )
        Toast.makeText(applicationContext, message, Toast.LENGTH_LONG).show()
    }

    private fun setupUi(binding: ActivitySetupBinding) {
        ViewCompat.setOnApplyWindowInsetsListener(binding.root) { view, insets ->
            val systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            view.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom)
            insets
        }

        binding.btnEnableKeyboard.setOnClickListener {
            safeAction {
                startActivity(Intent(Settings.ACTION_INPUT_METHOD_SETTINGS))
            }
        }

        binding.btnChooseKeyboard.setOnClickListener {
            safeAction {
                val imm = getSystemService(INPUT_METHOD_SERVICE) as InputMethodManager
                imm.showInputMethodPicker()
            }
        }

        binding.btnOpenSettings.setOnClickListener {
            openAzureSettings()
        }

        binding.btnMicPermission.setOnClickListener {
            safeAction {
                micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
            }
        }
    }

    private fun openAzureSettings() {
        try {
            val intent = Intent(this, SettingsActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP)
            }
            startActivity(intent)
        } catch (t: Throwable) {
            CrashReporter.record(applicationContext, t)
            Toast.makeText(
                this,
                "Could not open Azure settings: ${t.javaClass.simpleName}: ${t.message}",
                Toast.LENGTH_LONG
            ).show()
        }
    }

    private fun safeAction(block: () -> Unit) {
        try {
            block()
        } catch (t: Throwable) {
            CrashReporter.record(applicationContext, t)
            Toast.makeText(
                this,
                getString(R.string.action_failed) + ": " + (t.message ?: t.javaClass.simpleName),
                Toast.LENGTH_LONG
            ).show()
        }
    }
}
