package com.azureaikeyboard.ime

import android.Manifest
import android.content.pm.PackageManager
import android.inputmethodservice.InputMethodService
import android.view.View
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.ExtractedTextRequest
import android.view.inputmethod.InputConnection
import androidx.core.content.ContextCompat
import com.azureaikeyboard.R
import com.azureaikeyboard.azure.AzureApiException
import com.azureaikeyboard.azure.AzureOpenAiClient
import com.azureaikeyboard.azure.AzureSpeechClient
import com.azureaikeyboard.data.SecureSettings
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

    private lateinit var settings: SecureSettings
    private lateinit var openAiClient: AzureOpenAiClient
    private lateinit var speechClient: AzureSpeechClient
    private lateinit var keyboard: KeyboardController

    private var busy = false
    private var listening = false
    private var voiceJob: Job? = null
    private var recorder: WavAudioRecorder? = null

    override fun onCreate() {
        super.onCreate()
        settings = try {
            SecureSettings(this)
        } catch (_: Throwable) {
            // Last-resort: create again; SecureSettings already falls back internally.
            SecureSettings(applicationContext)
        }
        openAiClient = AzureOpenAiClient()
        speechClient = AzureSpeechClient()
    }

    override fun onCreateInputView(): View {
        keyboard = KeyboardController(this, this)
        return keyboard.view
    }

    override fun onStartInputView(info: EditorInfo?, restarting: Boolean) {
        super.onStartInputView(info, restarting)
        if (::keyboard.isInitialized) {
            keyboard.onStartInput(info)
            if (!busy) {
                keyboard.setStatus(getString(R.string.status_ready), isError = false)
            }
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
            openAiClient.fixGrammar(config, text)
        }
    }

    override fun onFormSentence() {
        runTextTransform(
            missingConfigMessage = R.string.error_missing_openai,
            workingMessage = R.string.status_working
        ) { config, text ->
            openAiClient.formSentence(config, text)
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

        val speechConfig = settings.getSpeechConfig()
        if (!speechConfig.isConfigured) {
            keyboard.setStatus(getString(R.string.error_missing_speech), isError = true)
            return
        }
        if (!settings.getOpenAiConfig().isConfigured) {
            keyboard.setStatus(getString(R.string.error_missing_openai), isError = true)
            return
        }
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO)
            != PackageManager.PERMISSION_GRANTED
        ) {
            keyboard.setStatus(getString(R.string.error_mic_permission), isError = true)
            // Open setup/settings so the user can grant mic from an activity context.
            val intent = packageManager.getLaunchIntentForPackage(packageName)
            intent?.addFlags(IntentFlagNewTask)
            startActivity(intent)
            return
        }

        listening = true
        busy = true
        keyboard.setBusy(true)
        keyboard.setListening(true)
        keyboard.setStatus(getString(R.string.status_listening), isError = false)

        val activeRecorder = WavAudioRecorder()
        recorder = activeRecorder

        voiceJob = serviceScope.launch {
            try {
                val wav = activeRecorder.recordUntilStopped()
                listening = false
                keyboard.setListening(false)
                keyboard.setStatus(getString(R.string.status_transcribing), isError = false)

                val tamil = withContext(Dispatchers.IO) {
                    speechClient.recognizeTamil(speechConfig, wav)
                }

                keyboard.setStatus(getString(R.string.status_translating), isError = false)
                val english = withContext(Dispatchers.IO) {
                    openAiClient.translateTamilToEnglish(settings.getOpenAiConfig(), tamil)
                }

                getCurrentInputConnection()?.commitText(english, 1)
                keyboard.setStatus(getString(R.string.status_done), isError = false)
            } catch (cancelled: kotlinx.coroutines.CancellationException) {
                throw cancelled
            } catch (e: AzureApiException) {
                keyboard.setStatus(e.message ?: getString(R.string.error_speech_failed), isError = true)
            } catch (e: Exception) {
                val message = when {
                    e.message?.contains("No speech", ignoreCase = true) == true ->
                        getString(R.string.error_empty_speech)
                    e.message?.contains("microphone", ignoreCase = true) == true ->
                        getString(R.string.error_mic_permission)
                    else -> getString(R.string.error_network)
                }
                keyboard.setStatus(message, isError = true)
            } finally {
                listening = false
                busy = false
                recorder = null
                keyboard.setListening(false)
                keyboard.setBusy(false)
            }
        }
    }

    private fun stopListeningAndProcess() {
        recorder?.stop()
        // Recording coroutine continues, uploads audio, then inserts text.
        keyboard.setStatus(getString(R.string.status_transcribing), isError = false)
    }

    private fun runTextTransform(
        missingConfigMessage: Int,
        workingMessage: Int,
        transform: suspend (com.azureaikeyboard.data.AzureOpenAiConfig, String) -> String
    ) {
        if (busy) return
        val config = settings.getOpenAiConfig()
        if (!config.isConfigured) {
            keyboard.setStatus(getString(missingConfigMessage), isError = true)
            return
        }

        val target = readTargetText()
        if (target == null || target.text.isBlank()) {
            keyboard.setStatus(getString(R.string.error_no_text), isError = true)
            return
        }

        busy = true
        keyboard.setBusy(true)
        keyboard.setStatus(getString(workingMessage), isError = false)

        serviceScope.launch {
            try {
                val source = target
                val result = withContext(Dispatchers.IO) {
                    transform(config, source.text)
                }
                replaceTargetText(source, result)
                keyboard.setStatus(getString(R.string.status_done), isError = false)
            } catch (e: AzureApiException) {
                keyboard.setStatus(e.message ?: getString(R.string.error_openai_failed), isError = true)
            } catch (_: Exception) {
                keyboard.setStatus(getString(R.string.error_network), isError = true)
            } finally {
                busy = false
                keyboard.setBusy(false)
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

        // Fallback: nearby surrounding text before cursor.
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

        // Last resort: delete nearby span then insert.
        val beforeLen = ic.getTextBeforeCursor(500, 0)?.length ?: 0
        val afterLen = ic.getTextAfterCursor(100, 0)?.length ?: 0
        ic.deleteSurroundingText(beforeLen, afterLen)
        ic.commitText(replacement, 1)
    }

    companion object {
        private const val IntentFlagNewTask = android.content.Intent.FLAG_ACTIVITY_NEW_TASK
    }
}
