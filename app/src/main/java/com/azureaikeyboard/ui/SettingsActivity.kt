package com.azureaikeyboard.ui

import android.app.Activity
import android.graphics.Color
import android.graphics.Typeface
import android.os.Bundle
import android.text.InputType
import android.util.TypedValue
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import com.azureaikeyboard.azure.AzureApiException
import com.azureaikeyboard.azure.AzureOpenAiClient
import com.azureaikeyboard.azure.AzureSpeechClient
import com.azureaikeyboard.data.AzureOpenAiConfig
import com.azureaikeyboard.data.AzureSpeechConfig
import com.azureaikeyboard.data.CrashReporter
import com.azureaikeyboard.data.SecureSettings
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Settings screen built with framework widgets only (no ViewBinding / Material).
 * Azure clients are created lazily so a client class-init bug cannot block opening Settings.
 */
class SettingsActivity : Activity() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private var secureSettings: SecureSettings? = null
    private var openAiClient: AzureOpenAiClient? = null
    private var speechClient: AzureSpeechClient? = null

    private lateinit var inputEndpoint: EditText
    private lateinit var inputApiKey: EditText
    private lateinit var inputDeployment: EditText
    private lateinit var inputApiVersion: EditText
    private lateinit var inputSpeechRegion: EditText
    private lateinit var inputSpeechKey: EditText
    private lateinit var testProgress: ProgressBar
    private lateinit var testResult: TextView
    private lateinit var btnTest: Button
    private lateinit var btnSave: Button

    override fun onCreate(savedInstanceState: Bundle?) {
        try {
            super.onCreate(savedInstanceState)
        } catch (t: Throwable) {
            CrashReporter.record(applicationContext, t)
            runCatching {
                setContentView(errorView("Activity start failed: ${t.javaClass.simpleName}: ${t.message}"))
            }
            return
        }

        try {
            secureSettings = SecureSettings(applicationContext)
            setContentView(buildUi())
            populateFields()
        } catch (t: Throwable) {
            CrashReporter.record(applicationContext, t)
            val cause = t.cause?.let { " | cause=${it.javaClass.simpleName}: ${it.message}" }.orEmpty()
            setContentView(
                errorView("Settings failed: ${t.javaClass.simpleName}: ${t.message}$cause")
            )
            Toast.makeText(
                applicationContext,
                "Settings error: ${t.javaClass.simpleName}",
                Toast.LENGTH_LONG
            ).show()
        }
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    private fun ensureClients() {
        if (openAiClient == null) {
            openAiClient = AzureOpenAiClient()
        }
        if (speechClient == null) {
            speechClient = AzureSpeechClient()
        }
    }

    private fun errorView(message: String): View {
        return TextView(this).apply {
            text = message
            setTextColor(Color.parseColor("#B91C1C"))
            setPadding(dp(24), dp(48), dp(24), dp(24))
            textSize = 15f
            setBackgroundColor(Color.parseColor("#F8FAFC"))
        }
    }

    private fun buildUi(): View {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.parseColor("#F8FAFC"))
            setPadding(dp(20), dp(28), dp(20), dp(28))
        }

        root.addView(sectionTitle("Azure AI Settings", 24f, bold = true))
        root.addView(
            bodyText("Keys stay on this device only. Do not share your APK if keys are saved.")
        )

        root.addView(sectionTitle("Azure OpenAI", 16f, accent = true))
        inputEndpoint = field("Endpoint (https://….openai.azure.com/)", InputType.TYPE_TEXT_VARIATION_URI)
        inputApiKey = field("API key", InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD)
        inputDeployment = field("Deployment name", InputType.TYPE_CLASS_TEXT)
        inputApiVersion = field("API version", InputType.TYPE_CLASS_TEXT)
        root.addView(inputEndpoint)
        root.addView(inputApiKey)
        root.addView(inputDeployment)
        root.addView(inputApiVersion)

        root.addView(sectionTitle("Azure Speech", 16f, accent = true))
        inputSpeechRegion = field("Region (e.g. eastus)", InputType.TYPE_CLASS_TEXT)
        inputSpeechKey = field(
            "Speech subscription key",
            InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
        )
        root.addView(inputSpeechRegion)
        root.addView(inputSpeechKey)

        btnTest = Button(this).apply {
            text = "Test Azure config"
            setOnClickListener { safeAction { testAzureConfig() } }
        }
        btnSave = Button(this).apply {
            text = "Save"
            setOnClickListener { safeAction { save(finishAfter = true) } }
        }
        testProgress = ProgressBar(this).apply {
            visibility = View.GONE
        }
        testResult = TextView(this).apply {
            setTextColor(Color.parseColor("#475569"))
            textSize = 13f
            setPadding(0, dp(8), 0, dp(8))
        }

        root.addView(btnTest, marginTop(dp(16)))
        root.addView(testProgress, marginTop(dp(8)))
        root.addView(testResult)
        root.addView(btnSave, marginTop(dp(8)))

        return ScrollView(this).apply {
            isFillViewport = true
            addView(
                root,
                ViewGroup.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                )
            )
        }
    }

    private fun populateFields() {
        val settings = secureSettings ?: return
        val openAi = settings.getOpenAiConfig()
        val speech = settings.getSpeechConfig()
        inputEndpoint.setText(openAi.endpoint)
        inputApiKey.setText(openAi.apiKey)
        inputDeployment.setText(openAi.deployment)
        inputApiVersion.setText(openAi.apiVersion)
        inputSpeechRegion.setText(speech.region)
        inputSpeechKey.setText(speech.subscriptionKey)
    }

    private fun currentOpenAiConfig(): AzureOpenAiConfig = AzureOpenAiConfig(
        endpoint = SecureSettings.normalizeEndpoint(inputEndpoint.text?.toString().orEmpty()),
        apiKey = inputApiKey.text?.toString().orEmpty().trim(),
        deployment = inputDeployment.text?.toString().orEmpty().trim(),
        apiVersion = inputApiVersion.text?.toString().orEmpty().trim()
            .ifBlank { SecureSettings.DEFAULT_API_VERSION }
    )

    private fun currentSpeechConfig(): AzureSpeechConfig = AzureSpeechConfig(
        region = inputSpeechRegion.text?.toString().orEmpty().trim(),
        subscriptionKey = inputSpeechKey.text?.toString().orEmpty().trim()
    )

    private fun save(finishAfter: Boolean) {
        val settings = secureSettings ?: error("Settings store unavailable")
        settings.save(currentOpenAiConfig(), currentSpeechConfig())
        Toast.makeText(this, "Settings saved", Toast.LENGTH_SHORT).show()
        if (finishAfter) finish()
    }

    private fun testAzureConfig() {
        val settings = secureSettings ?: error("Settings store unavailable")
        val openAi = currentOpenAiConfig()
        val speech = currentSpeechConfig()

        val lines = mutableListOf<String>()
        if (!openAi.isConfigured) {
            lines += "OpenAI: fill endpoint, API key, and deployment first"
        }
        if (!speech.isConfigured) {
            lines += "Speech: fill region and subscription key first"
        }
        if (lines.isNotEmpty()) {
            showTestResult(lines.joinToString("\n"), isError = true)
            return
        }

        try {
            ensureClients()
        } catch (t: Throwable) {
            CrashReporter.record(applicationContext, t)
            val cause = t.cause?.let { " | cause=${it.javaClass.simpleName}: ${it.message}" }.orEmpty()
            showTestResult(
                "Client init failed: ${t.javaClass.simpleName}: ${t.message}$cause",
                isError = true
            )
            return
        }

        val clientOpenAi = openAiClient ?: error("OpenAI client unavailable")
        val clientSpeech = speechClient ?: error("Speech client unavailable")

        btnTest.isEnabled = false
        btnSave.isEnabled = false
        testProgress.visibility = View.VISIBLE
        showTestResult("Testing Azure OpenAI and Speech…", isError = false)

        scope.launch {
            val results = mutableListOf<String>()
            var anyError = false

            try {
                withContext(Dispatchers.IO) { clientOpenAi.testConnection(openAi) }
                results += "OpenAI: OK"
            } catch (e: Exception) {
                anyError = true
                results += "OpenAI: ${friendlyError(e)}"
            }

            try {
                withContext(Dispatchers.IO) { clientSpeech.testConnection(speech) }
                results += "Speech: OK"
            } catch (e: Exception) {
                anyError = true
                results += "Speech: ${friendlyError(e)}"
            }

            if (!anyError) {
                results += "Both Azure OpenAI and Speech are working."
                try {
                    settings.save(openAi, speech)
                } catch (t: Throwable) {
                    anyError = true
                    results += "Save failed: ${t.message ?: "unknown error"}"
                }
            }

            showTestResult(results.joinToString("\n"), isError = anyError)
            testProgress.visibility = View.GONE
            btnTest.isEnabled = true
            btnSave.isEnabled = true
        }
    }

    private fun friendlyError(error: Exception): String {
        val message = when (error) {
            is AzureApiException -> error.message
            else -> error.message
        }.orEmpty()
        return message.ifBlank { "Network error — try again" }.take(180)
    }

    private fun showTestResult(message: String, isError: Boolean) {
        testResult.text = message
        testResult.setTextColor(
            Color.parseColor(if (isError) "#B91C1C" else "#0F766E")
        )
    }

    private fun safeAction(block: () -> Unit) {
        try {
            block()
        } catch (t: Throwable) {
            CrashReporter.record(applicationContext, t)
            Toast.makeText(
                this,
                "Something went wrong: ${t.message ?: t.javaClass.simpleName}",
                Toast.LENGTH_LONG
            ).show()
        }
    }

    private fun sectionTitle(
        text: String,
        sizeSp: Float,
        bold: Boolean = false,
        accent: Boolean = false
    ): TextView = TextView(this).apply {
        this.text = text
        textSize = sizeSp
        setTypeface(typeface, if (bold) Typeface.BOLD else Typeface.BOLD)
        setTextColor(Color.parseColor(if (accent) "#0F766E" else "#0F172A"))
        setPadding(0, dp(if (accent) 20 else 0), 0, dp(8))
    }

    private fun bodyText(text: String): TextView = TextView(this).apply {
        this.text = text
        textSize = 13f
        setTextColor(Color.parseColor("#475569"))
        setPadding(0, 0, 0, dp(8))
    }

    private fun field(hint: String, inputType: Int): EditText = EditText(this).apply {
        this.hint = hint
        this.inputType = inputType
        setSingleLine()
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
        setPadding(dp(12), dp(14), dp(12), dp(14))
        setBackgroundColor(Color.WHITE)
        setTextColor(Color.parseColor("#0F172A"))
        setHintTextColor(Color.parseColor("#94A3B8"))
        val lp = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        )
        lp.topMargin = dp(8)
        layoutParams = lp
    }

    private fun marginTop(top: Int): LinearLayout.LayoutParams =
        LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ).also { it.topMargin = top }

    private fun dp(value: Int): Int =
        TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_DIP,
            value.toFloat(),
            resources.displayMetrics
        ).toInt()
}
