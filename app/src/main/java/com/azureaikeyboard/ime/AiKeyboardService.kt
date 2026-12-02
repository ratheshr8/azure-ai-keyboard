package com.azureaikeyboard.ime

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.inputmethodservice.InputMethodService
import android.util.Log
import android.view.Gravity
import android.view.View
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.ExtractedTextRequest
import android.view.inputmethod.InputConnection
import android.widget.TextView
import androidx.core.content.ContextCompat
import com.azureaikeyboard.R
import com.azureaikeyboard.azure.AzureApiException
import com.azureaikeyboard.azure.AzureOpenAiClient
import com.azureaikeyboard.azure.AzureSpeechClient
import com.azureaikeyboard.data.SecureSettings
import com.azureaikeyboard.ui.SetupActivity
import com.azureaikeyboard.voice.WavAudioRecorder
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class AiKeyboardService : InputMethodService(), KeyboardController.Callbacks {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private var settings: SecureSettings? = null
    private var openAiClient: AzureOpenAiClient? = null
    private var speechClient: AzureSpeechClient? = null
    private var keyboard: KeyboardController? = null

    private var busy = false
    private var listening = false
    private var voiceJob: Job? = null
    private var recorder: WavAudioRecorder? = null

    override fun onCreate() {
        super.onCreate()
        try {
            settings = SecureSettings(applicationContext)
            openAiClient = AzureOpenAiClient()
            speechClient = AzureSpeechClient()
        } catch (t: Throwable) {
            Log.e(TAG, "IME onCreate failed", t)
        }
    }

    override fun onCreateInputView(): View {
        return try {
            val controller = KeyboardController(this, this)
            keyboard = controller
            controller.view
        } catch (t: Throwable) {
            Log.e(TAG, "IME keyboard inflate failed", t)
            TextView(this).apply {
                text = "Azure AI Keyboard failed to load. Open the app and try again."
                gravity = Gravity.CENTER
                setPadding(32, 48, 32, 48)
            }
        }
    }

    override fun onStartInputView(info: EditorInfo?, restarting: Boolean) {
        super.onStartInputView(info, restarting)
        keyboard?.onStartInput(info)
        if (!busy) {
            keyboard?.setStatus(getString(R.string.status_ready), isError = false)
        }
    }

    override fun onUpdateSelection(
        oldSelStart: Int,
        oldSelEnd: Int,
        newSelStart: Int,
        newSelEnd: Int,
        candidatesStart: Int,
        candidatesEnd: Int
    ) {
        super.onUpdateSelection(
            oldSelStart,
            oldSelEnd,
            newSelStart,
            newSelEnd,
            candidatesStart,
            candidatesEnd
        )
        if (oldSelStart != newSelStart || oldSelEnd != newSelEnd) {
            keyboard?.onSelectionUpdated()
        }
    }

    override fun onDestroy() {
        voiceJob?.cancel()
        recorder?.stop()
        serviceScope.cancel()
        super.onDestroy()
    }

    override fun inputConnection(): InputConnection? = getCurrentInputConnection()

    override fun isBusy(): Boolean = busy

    override fun onFixGrammar() {
        runTextTransform(
            missingConfigMessage = R.string.error_missing_openai,
            workingMessage = R.string.status_working
        ) { config, text ->
            requireNotNull(openAiClient).fixGrammar(config, text)
        }
    }

    override fun onFormSentence() {
        runTextTransform(
            missingConfigMessage = R.string.error_missing_openai,
            workingMessage = R.string.status_working
        ) { config, text ->
            requireNotNull(openAiClient).formSentence(config, text)
        }
    }

    override fun onVoiceToggle() {
        if (listening) {
            stopListeningAndProcess()
        } else {
            startListening()
        }
    }

    private fun startListening() {
        if (busy) return
        val kb = keyboard ?: return
        val localSettings = settings
        val localSpeech = speechClient
        val localOpenAi = openAiClient
        if (localSettings == null || localSpeech == null || localOpenAi == null) {
            kb.setStatus(getString(R.string.action_failed), isError = true)
            return
        }

        val speechConfig = localSettings.getSpeechConfig()
        if (!speechConfig.isConfigured) {
            kb.setStatus(getString(R.string.error_missing_speech), isError = true)
            return
        }
        if (!localSettings.getOpenAiConfig().isConfigured) {
            kb.setStatus(getString(R.string.error_missing_openai), isError = true)
            return
        }
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO)
            != PackageManager.PERMISSION_GRANTED
        ) {
            kb.setStatus(getString(R.string.error_mic_permission), isError = true)
            runCatching {
                val intent = Intent(this, SetupActivity::class.java).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                startActivity(intent)
            }
            return
        }

        listening = true
        busy = true
        kb.setBusy(true)
        kb.setListening(true)
        kb.setStatus(getString(R.string.status_listening), isError = false)

        val activeRecorder = WavAudioRecorder()
        recorder = activeRecorder

        voiceJob = serviceScope.launch {
            try {
                val wav = activeRecorder.recordUntilStopped()
                listening = false
                kb.setListening(false)
                kb.setStatus(getString(R.string.status_transcribing), isError = false)

                val tamil = withContext(Dispatchers.IO) {
                    localSpeech.recognizeTamil(speechConfig, wav)
                }

                kb.setStatus(getString(R.string.status_translating), isError = false)
                val english = withContext(Dispatchers.IO) {
                    localOpenAi.translateTamilToEnglish(localSettings.getOpenAiConfig(), tamil)
                }

                getCurrentInputConnection()?.commitText(english, 1)
                kb.setStatus(getString(R.string.status_done), isError = false)
            } catch (cancelled: kotlinx.coroutines.CancellationException) {
                throw cancelled
            } catch (e: AzureApiException) {
                kb.setStatus(e.message ?: getString(R.string.error_speech_failed), isError = true)
            } catch (e: Exception) {
                val message = when {
                    e.message?.contains("No speech", ignoreCase = true) == true ->
                        getString(R.string.error_empty_speech)
                    e.message?.contains("microphone", ignoreCase = true) == true ->
                        getString(R.string.error_mic_permission)
                    else -> getString(R.string.error_network)
                }
                kb.setStatus(message, isError = true)
            } finally {
                listening = false
                busy = false
                recorder = null
                kb.setListening(false)
                kb.setBusy(false)
            }
        }
    }

    private fun stopListeningAndProcess() {
        recorder?.stop()
        keyboard?.setStatus(getString(R.string.status_transcribing), isError = false)
    }

    private fun runTextTransform(
        missingConfigMessage: Int,
        workingMessage: Int,
        transform: suspend (com.azureaikeyboard.data.AzureOpenAiConfig, String) -> String
    ) {
        if (busy) return
        val kb = keyboard ?: return
        val localSettings = settings ?: run {
            kb.setStatus(getString(R.string.action_failed), isError = true)
            return
        }
        val config = localSettings.getOpenAiConfig()
        if (!config.isConfigured) {
            kb.setStatus(getString(missingConfigMessage), isError = true)
            return
        }

        val target = readTargetText()
        if (target == null || target.text.isBlank()) {
            kb.setStatus(getString(R.string.error_no_text), isError = true)
            return
        }

        busy = true
        kb.setBusy(true)
        kb.setStatus(getString(workingMessage), isError = false)

        serviceScope.launch {
            try {
                val source = target
                val result = withContext(Dispatchers.IO) {
                    transform(config, source.text)
                }
                replaceTargetText(source, result)
                kb.setStatus(getString(R.string.status_done), isError = false)
            } catch (e: AzureApiException) {
                kb.setStatus(e.message ?: getString(R.string.error_openai_failed), isError = true)
            } catch (_: Exception) {
                kb.setStatus(getString(R.string.error_network), isError = true)
            } finally {
                busy = false
                kb.setBusy(false)
            }
        }
    }

    private data class TargetText(
        val text: String,
        val selected: Boolean
    )

    private fun readTargetText(): TargetText? {
        val ic = getCurrentInputConnection() ?: return null
        val selected = ic.getSelectedText(0)?.toString()
        if (!selected.isNullOrBlank()) {
            return TargetText(selected, selected = true)
        }

        val extracted = ic.getExtractedText(ExtractedTextRequest(), 0)
        val full = extracted?.text?.toString()
        if (!full.isNullOrBlank()) {
            return TargetText(full, selected = false)
        }

        val before = ic.getTextBeforeCursor(500, 0)?.toString().orEmpty()
        val after = ic.getTextAfterCursor(100, 0)?.toString().orEmpty()
        val nearby = (before + after).trim()
        return if (nearby.isNotBlank()) TargetText(nearby, selected = false) else null
    }

    private fun replaceTargetText(target: TargetText, replacement: String) {
        val ic = getCurrentInputConnection() ?: return
        if (target.selected) {
            ic.commitText(replacement, 1)
            return
        }

        val extracted = ic.getExtractedText(ExtractedTextRequest(), 0)
        if (extracted?.text != null) {
            val length = extracted.text.length
            ic.setSelection(0, length)
            ic.commitText(replacement, 1)
            return
        }

        val beforeLen = ic.getTextBeforeCursor(500, 0)?.length ?: 0
        val afterLen = ic.getTextAfterCursor(100, 0)?.length ?: 0
        ic.deleteSurroundingText(beforeLen, afterLen)
        ic.commitText(replacement, 1)
    }

    companion object {
        private const val TAG = "AiKeyboardService"
    }
}
