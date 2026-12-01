package com.azureaikeyboard.ui

import android.os.Bundle
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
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

    private var binding: ActivitySettingsBinding? = null
    private var secureSettings: SecureSettings? = null
    private val openAiClient = AzureOpenAiClient()
    private val speechClient = AzureSpeechClient()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        try {
            val inflated = ActivitySettingsBinding.inflate(layoutInflater)
            binding = inflated
            setContentView(inflated.root)
            secureSettings = SecureSettings(applicationContext)
            bindUi(inflated)
        } catch (t: Throwable) {
            showFatalFallback(t)
        }
    }

    private fun showFatalFallback(t: Throwable) {
        val message = "Settings could not open:\n${t.javaClass.simpleName}: ${t.message}"
        val text = TextView(this).apply {
            this.text = message
            setPadding(48, 48, 48, 48)
            setTextColor(0xFFB91C1C.toInt())
            textSize = 15f
        }
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(0xFFF8FAFC.toInt())
            addView(text)
        }
        setContentView(root)
        Toast.makeText(applicationContext, message, Toast.LENGTH_LONG).show()
    }

    private fun bindUi(binding: ActivitySettingsBinding) {
        val settings = secureSettings ?: return

        ViewCompat.setOnApplyWindowInsetsListener(binding.root) { view, insets ->
            val systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            view.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom)
            insets
        }

        val openAi = settings.getOpenAiConfig()
        val speech = settings.getSpeechConfig()

        binding.inputEndpoint.setText(openAi.endpoint)
        binding.inputApiKey.setText(openAi.apiKey)
        binding.inputDeployment.setText(openAi.deployment)
        binding.inputApiVersion.setText(openAi.apiVersion)
        binding.inputSpeechRegion.setText(speech.region)
        binding.inputSpeechKey.setText(speech.subscriptionKey)

        binding.btnTest.setOnClickListener { safeAction { testAzureConfig() } }
        binding.btnSave.setOnClickListener { safeAction { save(finishAfter = true) } }
    }

    private fun requireBinding(): ActivitySettingsBinding =
        binding ?: error("Settings UI is not ready")

    private fun currentOpenAiConfig(): AzureOpenAiConfig {
        val binding = requireBinding()
        return AzureOpenAiConfig(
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
    }

    private fun currentSpeechConfig(): AzureSpeechConfig {
        val binding = requireBinding()
        return AzureSpeechConfig(
            region = binding.inputSpeechRegion.text?.toString().orEmpty().trim(),
            subscriptionKey = binding.inputSpeechKey.text?.toString().orEmpty().trim()
        )
    }

    private fun save(finishAfter: Boolean) {
        val settings = secureSettings ?: error("Settings store unavailable")
        settings.save(currentOpenAiConfig(), currentSpeechConfig())
        Toast.makeText(this, R.string.settings_saved, Toast.LENGTH_SHORT).show()
        if (finishAfter) finish()
    }

    private fun testAzureConfig() {
        val binding = requireBinding()
        val settings = secureSettings ?: error("Settings store unavailable")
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
                    settings.save(openAi, speech)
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
        val binding = this.binding ?: return
        binding.testResult.text = message
        binding.testResult.setTextColor(
            ContextCompat.getColor(
                this,
                if (isError) R.color.status_error else R.color.status_ok
            )
        )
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
