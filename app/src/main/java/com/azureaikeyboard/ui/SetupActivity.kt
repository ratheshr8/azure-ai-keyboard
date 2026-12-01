package com.azureaikeyboard.ui

import android.Manifest
import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import android.view.inputmethod.InputMethodManager
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.azureaikeyboard.R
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
        super.onCreate(savedInstanceState)
        try {
            val inflated = ActivitySetupBinding.inflate(layoutInflater)
            binding = inflated
            setContentView(inflated.root)
            setupUi(inflated)
        } catch (t: Throwable) {
            showFatalFallback(t)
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
            safeAction {
                startActivity(Intent(this, SettingsActivity::class.java))
            }
        }

        binding.btnMicPermission.setOnClickListener {
            safeAction {
                micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
            }
        }
    }

    private fun safeAction(block: () -> Unit) {
        try {
            block()
        } catch (t: Throwable) {
            Toast.makeText(
                this,
                getString(R.string.action_failed) + ": " + (t.message ?: t.javaClass.simpleName),
                Toast.LENGTH_LONG
            ).show()
        }
    }
}
