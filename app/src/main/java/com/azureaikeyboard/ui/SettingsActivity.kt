package com.azureaikeyboard.ui

import android.os.Bundle
import android.view.View
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.lifecycle.lifecycleScope
import com.azureaikeyboard.R
import com.azureaikeyboard.azure.AzureApiException
import com.azureaikeyboard.azure.AzureOpenAiClient
import com.azureaikeyboard.azure.AzureSpeechClient
import com.azureaikeyboard.data.AzureOpenAiConfig
import com.azureaikeyboard.data.AzureSpeechConfig
import com.azureaikeyboard.data.SecureSettings
import com.azureaikeyboard.databinding.ActivitySettingsBinding
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class SettingsActivity : AppCompatActivity() {

    private lateinit var binding: ActivitySettingsBinding
    private lateinit var secureSettings: SecureSettings
    private val openAiClient = AzureOpenAiClient()
    private val speechClient = AzureSpeechClient()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        try {
            binding = ActivitySettingsBinding.inflate(layoutInflater)
            setContentView(binding.root)
            secureSettings = SecureSettings(this)
            bindUi()
        } catch (t: Throwable) {
            Toast.makeText(
                applicationContext,
                "Settings error: ${t.javaClass.simpleName}: ${t.message}",
                Toast.LENGTH_LONG
            ).show()
            // Do not finish immediately without message — keep process alive for toast.
            window.decorView.postDelayed({ finish() }, 2500L)
        }
    }

    private fun bindUi() {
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

        binding.btnTest.setOnClickListener { testAzureConfig() }
        binding.btnSave.setOnClickListener { save(finishAfter = true) }
    }

    private fun currentOpenAiConfig(): AzureOpenAiConfig = AzureOpenAiConfig(
        endpoint = SecureSettings.normalizeEndpoint(
            binding.inputEndpoint.text?.toString().orEmpty()
        ),
        apiKey = binding.inputApiKey.text?.toString().orEmpty().trim(),
        deployment = binding.inputDeployment.text?.toString().orEmpty().trim(),
        apiVersion = binding.inputApiVersion.text?.toString()
            .orEmpty()
            .trim()
            .ifBlank { SecureSettings.DEFAULT_API_VERSION }
    )

    private fun currentSpeechConfig(): AzureSpeechConfig = AzureSpeechConfig(
        region = binding.inputSpeechRegion.text?.toString().orEmpty().trim(),
        subscriptionKey = binding.inputSpeechKey.text?.toString().orEmpty().trim()
    )

    private fun save(finishAfter: Boolean) {
        try {
            secureSettings.save(currentOpenAiConfig(), currentSpeechConfig())
            Toast.makeText(this, R.string.settings_saved, Toast.LENGTH_SHORT).show()
            if (finishAfter) finish()
        } catch (t: Throwable) {
            showTestResult("Save failed: ${t.message ?: "unknown error"}", isError = true)
            Toast.makeText(this, "Save failed: ${t.message}", Toast.LENGTH_LONG).show()
        }
    }

    private fun testAzureConfig() {
        val openAi = currentOpenAiConfig()
        val speech = currentSpeechConfig()

        val lines = mutableListOf<String>()
        if (!openAi.isConfigured) {
            lines += getString(R.string.test_openai_missing)
        }
        if (!speech.isConfigured) {
            lines += getString(R.string.test_speech_missing)
        }
        if (lines.isNotEmpty()) {
            showTestResult(lines.joinToString("\n"), isError = true)
            return
        }

        binding.btnTest.isEnabled = false
        binding.btnSave.isEnabled = false
        binding.testProgress.visibility = View.VISIBLE
        showTestResult(getString(R.string.test_running), isError = false)

        lifecycleScope.launch {
            val results = mutableListOf<String>()
            var anyError = false

            try {
                withContext(Dispatchers.IO) {
                    openAiClient.testConnection(openAi)
                }
                results += getString(R.string.test_openai_ok)
            } catch (e: Exception) {
                anyError = true
                results += "OpenAI: ${friendlyError(e)}"
            }

            try {
                withContext(Dispatchers.IO) {
                    speechClient.testConnection(speech)
                }
                results += getString(R.string.test_speech_ok)
            } catch (e: Exception) {
                anyError = true
                results += "Speech: ${friendlyError(e)}"
            }

            if (!anyError) {
                results += getString(R.string.test_all_ok)
                try {
                    secureSettings.save(openAi, speech)
                } catch (t: Throwable) {
                    anyError = true
                    results += "Save failed: ${t.message ?: "unknown error"}"
                }
            }

            showTestResult(results.joinToString("\n"), isError = anyError)
            binding.testProgress.visibility = View.GONE
            binding.btnTest.isEnabled = true
            binding.btnSave.isEnabled = true
        }
    }

    private fun friendlyError(error: Exception): String {
        val message = when (error) {
            is AzureApiException -> error.message
            else -> error.message
        }.orEmpty()
        return message.ifBlank { getString(R.string.error_network) }.take(180)
    }

    private fun showTestResult(message: String, isError: Boolean) {
        binding.testResult.text = message
        binding.testResult.setTextColor(
            ContextCompat.getColor(
                this,
                if (isError) R.color.status_error else R.color.status_ok
            )
        )
    }
}
