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
import com.azureaikeyboard.voice.EmptySpeechException
import com.azureaikeyboard.voice.RecordingCancelledException
import com.azureaikeyboard.voice.TanglishPipeline
import com.azureaikeyboard.voice.TanglishText
import com.azureaikeyboard.voice.VoiceEditorAnchor
import com.azureaikeyboard.voice.VoiceMode
import com.azureaikeyboard.voice.VoicePhase
import com.azureaikeyboard.voice.VoiceSessionController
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
    private var voiceJob: Job? = null
    private var recorder: WavAudioRecorder? = null
    private var editorInfo: EditorInfo? = null
    private var keyboardVisible = false

    private val voiceSessions = VoiceSessionController()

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
                text = "PesuKeys failed to load. Open the app and try again."
                gravity = Gravity.CENTER
                setPadding(32, 48, 32, 48)
            }
        }
    }

    override fun onStartInput(attribute: EditorInfo?, restarting: Boolean) {
        super.onStartInput(attribute, restarting)
        val previous = editorInfo
        editorInfo = attribute
        if (voiceSessions.isActive) {
            val fieldChanged =
                previous?.fieldId != attribute?.fieldId ||
                    previous?.packageName != attribute?.packageName ||
                    previous?.inputType != attribute?.inputType
            if (fieldChanged) {
                discardVoice(R.string.status_voice_discarded)
            }
        }
    }

    override fun onStartInputView(info: EditorInfo?, restarting: Boolean) {
        super.onStartInputView(info, restarting)
        keyboardVisible = true
        editorInfo = info
        keyboard?.onStartInput(info)
        if (!busy && !voiceSessions.isActive) {
            keyboard?.setStatus(getString(R.string.status_ready), isError = false)
            keyboard?.setVoicePhase(VoicePhase.IDLE, null)
        }
    }

    override fun onFinishInputView(finishingInput: Boolean) {
        keyboardVisible = false
        if (voiceSessions.isActive) {
            discardVoice(R.string.status_voice_discarded)
        }
        super.onFinishInputView(finishingInput)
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
            if (voiceSessions.isActive) {
                val session = voiceSessions.currentSession
                val anchor = session?.anchor
                val matches = anchor?.matches(editorInfo, getCurrentInputConnection()) == true
                if (!matches) {
                    discardVoice(R.string.status_voice_discarded)
                }
            }
        }
    }

    override fun onDestroy() {
        cancelVoiceInternal(showStatus = false)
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

    override fun onVoiceToggle(mode: VoiceMode) {
        val session = voiceSessions.currentSession
        if (voiceSessions.isActive && session?.mode == mode &&
            voiceSessions.currentPhase == VoicePhase.LISTENING
        ) {
            stopListeningAndProcess()
            return
        }
        if (voiceSessions.isActive) {
            // Switching modes or tapping the other chip cancels the in-flight session.
            discardVoice(R.string.status_voice_cancelled)
        }
        if (busy && !voiceSessions.isActive) {
            keyboard?.setStatus(getString(R.string.status_voice_busy), isError = true)
            return
        }
        startListening(mode)
    }

    override fun onVoiceCancel() {
        discardVoice(R.string.status_voice_cancelled)
    }

    private fun startListening(mode: VoiceMode) {
        if (busy) return
        val kb = keyboard ?: return
        val info = editorInfo ?: currentInputEditorInfo

        if (VoiceEditorAnchor.isPasswordField(info)) {
            kb.setStatus(getString(R.string.error_password_field), isError = true)
            return
        }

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

        val ic = getCurrentInputConnection()
        val anchor = VoiceEditorAnchor.capture(info, ic)
        if (anchor == null) {
            kb.setStatus(getString(R.string.action_failed), isError = true)
            return
        }

        val session = voiceSessions.start(mode, anchor)
        busy = true
        kb.setBusy(true)
        kb.setVoicePhase(VoicePhase.LISTENING, mode)
        kb.setStatus(
            getString(
                if (mode == VoiceMode.TANGLISH) R.string.status_listening_tanglish
                else R.string.status_listening_tamil_en
            ),
            isError = false
        )

        val activeRecorder = WavAudioRecorder()
        recorder = activeRecorder

        voiceJob = serviceScope.launch {
            val myJob = coroutineContext[kotlinx.coroutines.Job]
            try {
                val wav = try {
                    activeRecorder.recordUntilStopped()
                } catch (_: RecordingCancelledException) {
                    if (voiceSessions.isCancelled(session.generation) ||
                        !voiceSessions.isGenerationCurrent(session.generation)
                    ) {
                        return@launch
                    }
                    // Stop honored during startup before any samples — leave field untouched.
                    kb.setStatus(getString(R.string.error_empty_speech), isError = true)
                    return@launch
                }

                if (!voiceSessions.isGenerationCurrent(session.generation)) {
                    return@launch
                }
                if (!voiceSessions.markTranscribing(session.generation)) {
                    return@launch
                }

                kb.setVoicePhase(VoicePhase.TRANSCRIBING, mode)
                kb.setStatus(getString(R.string.status_transcribing), isError = false)

                val recognized = withContext(Dispatchers.IO) {
                    localSpeech.recognize(speechConfig, wav, language = "ta-IN")
                }

                if (!voiceSessions.isGenerationCurrent(session.generation)) {
                    return@launch
                }

                val result = when (mode) {
                    VoiceMode.TAMIL_TO_EN -> {
                        kb.setStatus(getString(R.string.status_translating), isError = false)
                        withContext(Dispatchers.IO) {
                            localOpenAi.translateTamilToEnglish(
                                localSettings.getOpenAiConfig(),
                                recognized
                            )
                        }
                    }
                    VoiceMode.TANGLISH -> {
                        TanglishPipeline.fromRecognition(recognized) { tamilScript ->
                            localOpenAi.toTanglish(localSettings.getOpenAiConfig(), tamilScript)
                        }
                    }
                }

                if (!TanglishText.isUsableSpeech(result)) {
                    throw EmptySpeechException()
                }

                val stillValid = voiceSessions.stillValid(
                    generation = session.generation,
                    anchorStillMatches = session.anchor.matches(
                        editorInfo ?: currentInputEditorInfo,
                        getCurrentInputConnection()
                    ),
                    keyboardVisible = keyboardVisible
                )
                if (!stillValid) {
                    kb.setStatus(getString(R.string.status_voice_discarded), isError = true)
                    return@launch
                }

                insertAtAnchor(session.anchor, TanglishText.sanitizeOutput(result))
                kb.onSelectionUpdated()
                kb.setStatus(getString(R.string.status_done), isError = false)
            } catch (cancelled: kotlinx.coroutines.CancellationException) {
                throw cancelled
            } catch (_: EmptySpeechException) {
                if (voiceJob === myJob) {
                    kb.setStatus(getString(R.string.error_empty_speech), isError = true)
                }
            } catch (e: AzureApiException) {
                if (voiceJob === myJob) {
                    val message = when {
                        e.message?.contains("No speech", ignoreCase = true) == true ->
                            getString(R.string.error_empty_speech)
                        else -> e.message ?: getString(R.string.error_speech_failed)
                    }
                    kb.setStatus(message, isError = true)
                }
            } catch (e: Exception) {
                if (voiceJob === myJob) {
                    val message = when {
                        e.message?.contains("No speech", ignoreCase = true) == true ->
                            getString(R.string.error_empty_speech)
                        e.message?.contains("microphone", ignoreCase = true) == true ->
                            getString(R.string.error_mic_permission)
                        else -> getString(R.string.error_network)
                    }
                    kb.setStatus(message, isError = true)
                }
            } finally {
                // Do not wipe a newer voice session that replaced this job.
                if (voiceJob === myJob) {
                    voiceSessions.complete(session.generation)
                    listeningCleanup()
                }
            }
        }
    }

    private fun stopListeningAndProcess() {
        recorder?.stop()
        val mode = voiceSessions.currentSession?.mode
        keyboard?.setVoicePhase(VoicePhase.TRANSCRIBING, mode)
        keyboard?.setStatus(getString(R.string.status_transcribing), isError = false)
    }

    private fun discardVoice(statusRes: Int) {
        cancelVoiceInternal(showStatus = true, statusRes = statusRes)
    }

    private fun cancelVoiceInternal(
        showStatus: Boolean,
        statusRes: Int = R.string.status_voice_cancelled
    ) {
        voiceSessions.cancel()
        recorder?.stop()
        voiceJob?.cancel()
        voiceJob = null
        recorder = null
        busy = false
        val kb = keyboard
        kb?.setBusy(false)
        kb?.setVoicePhase(VoicePhase.IDLE, null)
        if (showStatus) {
            val asError = statusRes == R.string.status_voice_discarded
            kb?.setStatus(getString(statusRes), isError = asError)
        }
    }

    private fun listeningCleanup() {
        busy = false
        recorder = null
        voiceJob = null
        val kb = keyboard
        kb?.setBusy(false)
        kb?.setVoicePhase(VoicePhase.IDLE, null)
    }

    /**
     * Inserts [text] at the captured cursor/selection only when the anchor still matches.
     */
    private fun insertAtAnchor(anchor: VoiceEditorAnchor, text: String) {
        val ic = getCurrentInputConnection() ?: return
        val info = editorInfo ?: currentInputEditorInfo
        if (!anchor.matches(info, ic)) return
        // commitText replaces an active selection, otherwise inserts at the cursor.
        ic.commitText(text, 1)
    }

    private fun runTextTransform(
        missingConfigMessage: Int,
        workingMessage: Int,
        transform: suspend (com.azureaikeyboard.data.AzureOpenAiConfig, String) -> String
    ) {
        if (busy || voiceSessions.isActive) return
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
