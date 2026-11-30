package com.azureaikeyboard.ui

import android.os.Bundle
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.azureaikeyboard.R
import com.azureaikeyboard.data.AzureOpenAiConfig
import com.azureaikeyboard.data.AzureSpeechConfig
import com.azureaikeyboard.data.SecureSettings
import com.azureaikeyboard.databinding.ActivitySettingsBinding

class SettingsActivity : AppCompatActivity() {

    private lateinit var binding: ActivitySettingsBinding
    private lateinit var secureSettings: SecureSettings

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivitySettingsBinding.inflate(layoutInflater)
        setContentView(binding.root)

        secureSettings = SecureSettings(this)

        ViewCompat.setOnApplyWindowInsetsListener(binding.root) { view, insets ->
            val systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            view.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom)
            insets
        }

        val openAi = secureSettings.getOpenAiConfig()
        val speech = secureSettings.getSpeechConfig()

        binding.inputEndpoint.setText(openAi.endpoint)
        binding.inputApiKey.setText(openAi.apiKey)
        binding.inputDeployment.setText(openAi.deployment)
        binding.inputApiVersion.setText(openAi.apiVersion)
        binding.inputSpeechRegion.setText(speech.region)
        binding.inputSpeechKey.setText(speech.subscriptionKey)

        binding.btnSave.setOnClickListener { save() }
    }

    private fun save() {
        val openAi = AzureOpenAiConfig(
            endpoint = binding.inputEndpoint.text?.toString().orEmpty(),
            apiKey = binding.inputApiKey.text?.toString().orEmpty(),
            deployment = binding.inputDeployment.text?.toString().orEmpty(),
            apiVersion = binding.inputApiVersion.text?.toString()
                .orEmpty()
                .ifBlank { SecureSettings.DEFAULT_API_VERSION }
        )
        val speech = AzureSpeechConfig(
            region = binding.inputSpeechRegion.text?.toString().orEmpty(),
            subscriptionKey = binding.inputSpeechKey.text?.toString().orEmpty()
        )
        secureSettings.save(openAi, speech)
        Toast.makeText(this, R.string.settings_saved, Toast.LENGTH_SHORT).show()
        finish()
    }
}
