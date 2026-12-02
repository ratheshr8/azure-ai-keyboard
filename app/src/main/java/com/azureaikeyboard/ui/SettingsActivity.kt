package com.azureaikeyboard.ui

import android.app.Activity
import android.graphics.Color
import android.graphics.Typeface
import android.os.Bundle
import android.text.InputType
import android.util.TypedValue
import android.view.View
import android.view.ViewGroup
import android.widget.AdapterView
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.ScrollView
import android.widget.Spinner
import android.widget.TextView
import android.widget.Toast
import com.azureaikeyboard.data.CrashReporter
import com.azureaikeyboard.data.ProviderSettings
import com.azureaikeyboard.data.SecureSettings
import com.azureaikeyboard.provider.LlmGateway
import com.azureaikeyboard.provider.LlmProvider
import com.azureaikeyboard.provider.ProviderException
import com.azureaikeyboard.provider.SpeechGateway
import com.azureaikeyboard.provider.SpeechProvider
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Settings screen built with framework widgets only (no ViewBinding / Material).
 * Clients are created lazily so a client class-init bug cannot block opening Settings.
 */
class SettingsActivity : Activity() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private var secureSettings: SecureSettings? = null
    private var llmGateway: LlmGateway? = null
    private var speechGateway: SpeechGateway? = null

    private lateinit var llmSpinner: Spinner
    private lateinit var speechSpinner: Spinner

    private lateinit var azureSection: LinearLayout
    private lateinit var openaiSection: LinearLayout
    private lateinit var openrouterSection: LinearLayout
    private lateinit var anthropicSection: LinearLayout
    private lateinit var geminiSection: LinearLayout
    private lateinit var azureSpeechSection: LinearLayout
    private lateinit var whisperSection: LinearLayout

    private lateinit var inputEndpoint: EditText
    private lateinit var inputApiKey: EditText
    private lateinit var inputDeployment: EditText
    private lateinit var inputApiVersion: EditText
    private lateinit var inputOpenaiKey: EditText
    private lateinit var inputOpenaiModel: EditText
    private lateinit var inputOpenrouterKey: EditText
    private lateinit var inputOpenrouterModel: EditText
    private lateinit var inputAnthropicKey: EditText
    private lateinit var inputAnthropicModel: EditText
    private lateinit var inputGeminiKey: EditText
    private lateinit var inputGeminiModel: EditText
    private lateinit var inputSpeechRegion: EditText
    private lateinit var inputSpeechKey: EditText
    private lateinit var inputWhisperKey: EditText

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
            refreshSections()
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
        if (llmGateway == null) llmGateway = LlmGateway()
        if (speechGateway == null) speechGateway = SpeechGateway()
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

        root.addView(sectionTitle("PesuKeys Settings", 24f, bold = true))
        root.addView(
            bodyText("Keys stay on this device only. Pick any major LLM and speech provider.")
        )

        root.addView(sectionTitle("Providers", 16f, accent = true))
        root.addView(bodyText("LLM provider"))
        llmSpinner = spinner(LlmProvider.entries.map { it.label })
        root.addView(llmSpinner)
        root.addView(bodyText("Speech provider"))
        speechSpinner = spinner(SpeechProvider.entries.map { it.label })
        root.addView(speechSpinner)

        val selectionListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(
                parent: AdapterView<*>?,
                view: View?,
                position: Int,
                id: Long
            ) {
                refreshSections()
            }

            override fun onNothingSelected(parent: AdapterView<*>?) = Unit
        }
        llmSpinner.onItemSelectedListener = selectionListener
        speechSpinner.onItemSelectedListener = selectionListener

        azureSection = credentialBlock("Azure OpenAI") {
            inputEndpoint = field("Endpoint (https://….openai.azure.com/)", InputType.TYPE_TEXT_VARIATION_URI)
            inputApiKey = field("API key", InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD)
            inputDeployment = field("Deployment name", InputType.TYPE_CLASS_TEXT)
            inputApiVersion = field("API version", InputType.TYPE_CLASS_TEXT)
            addView(inputEndpoint)
            addView(inputApiKey)
            addView(inputDeployment)
            addView(inputApiVersion)
        }
        openaiSection = credentialBlock("OpenAI") {
            inputOpenaiKey = field("OpenAI API key", InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD)
            inputOpenaiModel = field("Model (e.g. gpt-4o-mini)", InputType.TYPE_CLASS_TEXT)
            addView(inputOpenaiKey)
            addView(inputOpenaiModel)
            addView(bodyText("Also used for Whisper if no separate Whisper key is set."))
        }
        openrouterSection = credentialBlock("OpenRouter") {
            inputOpenrouterKey = field(
                "OpenRouter API key",
                InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
            )
            inputOpenrouterModel = field(
                "Model (e.g. openai/gpt-4o-mini)",
                InputType.TYPE_CLASS_TEXT
            )
            addView(inputOpenrouterKey)
            addView(inputOpenrouterModel)
        }
        anthropicSection = credentialBlock("Anthropic") {
            inputAnthropicKey = field(
                "Anthropic API key",
                InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
            )
            inputAnthropicModel = field(
                "Model (e.g. claude-3-5-haiku-latest)",
                InputType.TYPE_CLASS_TEXT
            )
            addView(inputAnthropicKey)
            addView(inputAnthropicModel)
        }
        geminiSection = credentialBlock("Google Gemini") {
            inputGeminiKey = field(
                "Gemini API key",
                InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
            )
            inputGeminiModel = field("Model (e.g. gemini-2.0-flash)", InputType.TYPE_CLASS_TEXT)
            addView(inputGeminiKey)
            addView(inputGeminiModel)
        }
        azureSpeechSection = credentialBlock("Azure Speech") {
            inputSpeechRegion = field("Region (e.g. eastus)", InputType.TYPE_CLASS_TEXT)
            inputSpeechKey = field(
                "Speech subscription key",
                InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
            )
            addView(inputSpeechRegion)
            addView(inputSpeechKey)
        }
        whisperSection = credentialBlock("OpenAI Whisper") {
            inputWhisperKey = field(
                "Whisper key (optional — defaults to OpenAI key)",
                InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
            )
            addView(inputWhisperKey)
            addView(bodyText("Leave blank to reuse the OpenAI API key above."))
        }

        root.addView(azureSection)
        root.addView(openaiSection)
        root.addView(openrouterSection)
        root.addView(anthropicSection)
        root.addView(geminiSection)
        root.addView(azureSpeechSection)
        root.addView(whisperSection)

        btnTest = Button(this).apply {
            text = "Test AI config"
            setOnClickListener { safeAction { testConfig() } }
        }
        btnSave = Button(this).apply {
            text = "Save"
            setOnClickListener { safeAction { save(finishAfter = true) } }
        }
        testProgress = ProgressBar(this).apply { visibility = View.GONE }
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

    private fun credentialBlock(
        title: String,
        fill: LinearLayout.() -> Unit
    ): LinearLayout = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        addView(sectionTitle(title, 16f, accent = true))
        fill()
    }

    private fun spinner(labels: List<String>): Spinner = Spinner(this).apply {
        adapter = ArrayAdapter(
            this@SettingsActivity,
            android.R.layout.simple_spinner_dropdown_item,
            labels
        )
        val lp = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        )
        lp.topMargin = dp(4)
        lp.bottomMargin = dp(8)
        layoutParams = lp
        setBackgroundColor(Color.WHITE)
        setPadding(dp(8), dp(8), dp(8), dp(8))
    }

    private fun refreshSections() {
        val llm = selectedLlm()
        val speech = selectedSpeech()
        azureSection.visibility =
            if (llm == LlmProvider.AZURE_OPENAI) View.VISIBLE else View.GONE
        openaiSection.visibility =
            if (llm == LlmProvider.OPENAI || speech == SpeechProvider.OPENAI_WHISPER) {
                View.VISIBLE
            } else {
                View.GONE
            }
        openrouterSection.visibility =
            if (llm == LlmProvider.OPENROUTER) View.VISIBLE else View.GONE
        anthropicSection.visibility =
            if (llm == LlmProvider.ANTHROPIC) View.VISIBLE else View.GONE
        geminiSection.visibility =
            if (llm == LlmProvider.GOOGLE_GEMINI) View.VISIBLE else View.GONE
        azureSpeechSection.visibility =
            if (speech == SpeechProvider.AZURE_SPEECH) View.VISIBLE else View.GONE
        whisperSection.visibility =
            if (speech == SpeechProvider.OPENAI_WHISPER) View.VISIBLE else View.GONE
    }

    private fun selectedLlm(): LlmProvider =
        LlmProvider.entries.getOrElse(llmSpinner.selectedItemPosition) { LlmProvider.AZURE_OPENAI }

    private fun selectedSpeech(): SpeechProvider =
        SpeechProvider.entries.getOrElse(speechSpinner.selectedItemPosition) {
            SpeechProvider.AZURE_SPEECH
        }

    private fun populateFields() {
        val settings = secureSettings ?: return
        val cfg = settings.getProviderSettings()
        llmSpinner.setSelection(LlmProvider.entries.indexOf(cfg.llmProvider).coerceAtLeast(0))
        speechSpinner.setSelection(
            SpeechProvider.entries.indexOf(cfg.speechProvider).coerceAtLeast(0)
        )
        inputEndpoint.setText(cfg.azureEndpoint)
        inputApiKey.setText(cfg.azureApiKey)
        inputDeployment.setText(cfg.azureDeployment)
        inputApiVersion.setText(cfg.azureApiVersion)
        inputOpenaiKey.setText(cfg.openaiApiKey)
        inputOpenaiModel.setText(cfg.openaiModel)
        inputOpenrouterKey.setText(cfg.openrouterApiKey)
        inputOpenrouterModel.setText(cfg.openrouterModel)
        inputAnthropicKey.setText(cfg.anthropicApiKey)
        inputAnthropicModel.setText(cfg.anthropicModel)
        inputGeminiKey.setText(cfg.geminiApiKey)
        inputGeminiModel.setText(cfg.geminiModel)
        inputSpeechRegion.setText(cfg.azureSpeechRegion)
        inputSpeechKey.setText(cfg.azureSpeechKey)
        inputWhisperKey.setText(cfg.whisperApiKey)
    }

    private fun currentSettings(): ProviderSettings = ProviderSettings(
        llmProvider = selectedLlm(),
        speechProvider = selectedSpeech(),
        azureEndpoint = SecureSettings.normalizeEndpoint(inputEndpoint.text?.toString().orEmpty()),
        azureApiKey = inputApiKey.text?.toString().orEmpty().trim(),
        azureDeployment = inputDeployment.text?.toString().orEmpty().trim(),
        azureApiVersion = inputApiVersion.text?.toString().orEmpty().trim()
            .ifBlank { SecureSettings.DEFAULT_API_VERSION },
        openaiApiKey = inputOpenaiKey.text?.toString().orEmpty().trim(),
        openaiModel = inputOpenaiModel.text?.toString().orEmpty().trim()
            .ifBlank { ProviderSettings.DEFAULT_OPENAI_MODEL },
        openrouterApiKey = inputOpenrouterKey.text?.toString().orEmpty().trim(),
        openrouterModel = inputOpenrouterModel.text?.toString().orEmpty().trim()
            .ifBlank { ProviderSettings.DEFAULT_OPENROUTER_MODEL },
        anthropicApiKey = inputAnthropicKey.text?.toString().orEmpty().trim(),
        anthropicModel = inputAnthropicModel.text?.toString().orEmpty().trim()
            .ifBlank { ProviderSettings.DEFAULT_ANTHROPIC_MODEL },
        geminiApiKey = inputGeminiKey.text?.toString().orEmpty().trim(),
        geminiModel = inputGeminiModel.text?.toString().orEmpty().trim()
            .ifBlank { ProviderSettings.DEFAULT_GEMINI_MODEL },
        azureSpeechRegion = inputSpeechRegion.text?.toString().orEmpty().trim(),
        azureSpeechKey = inputSpeechKey.text?.toString().orEmpty().trim(),
        whisperApiKey = inputWhisperKey.text?.toString().orEmpty().trim()
    )

    private fun save(finishAfter: Boolean) {
        val settings = secureSettings ?: error("Settings store unavailable")
        settings.save(currentSettings())
        Toast.makeText(this, "Settings saved", Toast.LENGTH_SHORT).show()
        if (finishAfter) finish()
    }

    private fun testConfig() {
        val settingsStore = secureSettings ?: error("Settings store unavailable")
        val cfg = currentSettings()
        val lines = mutableListOf<String>()
        if (!cfg.llmConfigured()) lines += "LLM: ${cfg.missingLlmHint()}"
        if (!cfg.speechConfigured()) lines += "Speech: ${cfg.missingSpeechHint()}"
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

        val llm = llmGateway ?: error("LLM gateway unavailable")
        val speech = speechGateway ?: error("Speech gateway unavailable")

        btnTest.isEnabled = false
        btnSave.isEnabled = false
        testProgress.visibility = View.VISIBLE
        showTestResult(
            "Testing ${cfg.llmProvider.label} and ${cfg.speechProvider.label}…",
            isError = false
        )

        scope.launch {
            val results = mutableListOf<String>()
            var anyError = false

            try {
                withContext(Dispatchers.IO) { llm.testConnection(cfg) }
                results += "${cfg.llmProvider.label}: OK"
            } catch (e: Exception) {
                anyError = true
                results += "${cfg.llmProvider.label}: ${friendlyError(e)}"
            }

            try {
                withContext(Dispatchers.IO) { speech.testConnection(cfg) }
                results += "${cfg.speechProvider.label}: OK"
            } catch (e: Exception) {
                anyError = true
                results += "${cfg.speechProvider.label}: ${friendlyError(e)}"
            }

            if (!anyError) {
                results += "Both providers are working."
                try {
                    settingsStore.save(cfg)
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
            is ProviderException -> error.message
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
