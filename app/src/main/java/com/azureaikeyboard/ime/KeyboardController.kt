package com.azureaikeyboard.ime

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.graphics.Typeface
import android.os.Handler
import android.os.Looper
import android.util.TypedValue
import android.view.ContextThemeWrapper
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.LayoutInflater
import android.view.MotionEvent
import android.view.View
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputConnection
import android.view.inputmethod.InputMethodManager
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.core.content.ContextCompat
import com.azureaikeyboard.R
import com.azureaikeyboard.databinding.KeyboardViewBinding
import com.azureaikeyboard.ui.SettingsActivity
import com.azureaikeyboard.voice.VoiceMode
import com.azureaikeyboard.voice.VoicePhase

class KeyboardController(
    baseContext: Context,
    private val callbacks: Callbacks
) {

    interface Callbacks {
        fun inputConnection(): InputConnection?
        fun onFixGrammar()
        fun onFormSentence()
        fun onVoiceToggle(mode: VoiceMode)
        fun onVoiceCancel()
        fun isBusy(): Boolean
    }

    private data class BoundKey(
        val spec: KeySpec,
        val view: TextView
    )

    // IME service context is not themed; wrap so layout inflation never crashes on attrs.
    private val context: Context =
        ContextThemeWrapper(baseContext, R.style.Theme_AzureAiKeyboard_Keyboard)

    private val binding: KeyboardViewBinding =
        KeyboardViewBinding.inflate(LayoutInflater.from(context))

    val view: View get() = binding.root

    private val keyPreview = KeyPreviewPopup(context)
    private val boundKeys = mutableListOf<BoundKey>()

    private var editorInfo: EditorInfo? = null

    private var shiftOn = false
    private var shiftLocked = false
    /** Caps requested by the editor at the cursor (sentences/words/characters). */
    private var autoCaps = false
    /** User turned Shift off while the editor still wants caps. */
    private var forceLowercase = false
    private var symbolsMode = false

    private val lettersActive: Boolean
        get() = when {
            shiftLocked -> true
            forceLowercase -> false
            shiftOn -> true
            else -> autoCaps
        }

    init {
        binding.btnFixGrammar.setOnClickListener {
            runCatching { if (!callbacks.isBusy()) callbacks.onFixGrammar() }
        }
        binding.btnFormSentence.setOnClickListener {
            runCatching { if (!callbacks.isBusy()) callbacks.onFormSentence() }
        }
        binding.btnVoiceTamilEn.setOnClickListener {
            runCatching { callbacks.onVoiceToggle(VoiceMode.TAMIL_TO_EN) }
        }
        binding.btnVoiceTanglish.setOnClickListener {
            runCatching { callbacks.onVoiceToggle(VoiceMode.TANGLISH) }
        }
        binding.btnVoiceCancel.setOnClickListener {
            runCatching { callbacks.onVoiceCancel() }
        }
        binding.btnSettings.setOnClickListener { openSettings() }
        binding.root.addOnAttachStateChangeListener(object : View.OnAttachStateChangeListener {
            override fun onViewAttachedToWindow(v: View) = Unit
            override fun onViewDetachedFromWindow(v: View) {
                keyPreview.dismiss()
            }
        })
        rebuildLayout()
        setStatus(context.getString(R.string.status_ready), isError = false)
    }

    private fun openSettings() {
        keyPreview.dismiss()
        try {
            val intent = Intent(context, SettingsActivity::class.java).apply {
                addFlags(
                    Intent.FLAG_ACTIVITY_NEW_TASK or
                        Intent.FLAG_ACTIVITY_CLEAR_TOP or
                        Intent.FLAG_ACTIVITY_SINGLE_TOP or
                        Intent.FLAG_ACTIVITY_EXCLUDE_FROM_RECENTS
                )
            }
            context.startActivity(intent)
        } catch (t: Throwable) {
            Toast.makeText(
                context,
                "Could not open settings: ${t.javaClass.simpleName}: ${t.message}",
                Toast.LENGTH_LONG
            ).show()
        }
    }

    private fun showInputMethodPicker() {
        keyPreview.dismiss()
        try {
            val imm = context.getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
            imm.showInputMethodPicker()
        } catch (t: Throwable) {
            Toast.makeText(
                context,
                "Could not open keyboard picker: ${t.message ?: t.javaClass.simpleName}",
                Toast.LENGTH_SHORT
            ).show()
        }
    }

    fun setStatus(message: String, isError: Boolean) {
        binding.statusText.text = message
        binding.statusText.setTextColor(
            ContextCompat.getColor(
                context,
                if (isError) R.color.status_error else R.color.status_muted
            )
        )
    }

    fun setBusy(busy: Boolean) {
        binding.progressBar.visibility = if (busy) View.VISIBLE else View.GONE
        binding.btnFixGrammar.isEnabled = !busy
        binding.btnFormSentence.isEnabled = !busy
        binding.btnFixGrammar.alpha = if (busy) 0.5f else 1f
        binding.btnFormSentence.alpha = if (busy) 0.5f else 1f
    }

    /**
     * Updates Tamil→EN / Tanglish chips and Cancel visibility for the voice session.
     */
    fun setVoicePhase(phase: VoicePhase, activeMode: VoiceMode?) {
        val listeningOrWorking = phase == VoicePhase.LISTENING || phase == VoicePhase.TRANSCRIBING
        binding.btnVoiceCancel.visibility = if (listeningOrWorking) View.VISIBLE else View.GONE

        styleVoiceChip(
            chip = binding.btnVoiceTamilEn,
            labelRes = R.string.action_voice_tamil_en,
            active = activeMode == VoiceMode.TAMIL_TO_EN && listeningOrWorking,
            enabled = !listeningOrWorking || activeMode == VoiceMode.TAMIL_TO_EN
        )
        styleVoiceChip(
            chip = binding.btnVoiceTanglish,
            labelRes = R.string.action_voice_tanglish,
            active = activeMode == VoiceMode.TANGLISH && listeningOrWorking,
            enabled = !listeningOrWorking || activeMode == VoiceMode.TANGLISH
        )

        when {
            phase == VoicePhase.LISTENING && activeMode == VoiceMode.TAMIL_TO_EN -> {
                binding.btnVoiceTamilEn.text = context.getString(R.string.status_listening_tamil_en)
            }
            phase == VoicePhase.LISTENING && activeMode == VoiceMode.TANGLISH -> {
                binding.btnVoiceTanglish.text = context.getString(R.string.status_listening_tanglish)
            }
            phase == VoicePhase.TRANSCRIBING && activeMode == VoiceMode.TAMIL_TO_EN -> {
                binding.btnVoiceTamilEn.text = context.getString(R.string.status_transcribing)
            }
            phase == VoicePhase.TRANSCRIBING && activeMode == VoiceMode.TANGLISH -> {
                binding.btnVoiceTanglish.text = context.getString(R.string.status_transcribing)
            }
        }
    }

    private fun styleVoiceChip(
        chip: TextView,
        labelRes: Int,
        active: Boolean,
        enabled: Boolean
    ) {
        chip.isEnabled = enabled
        chip.alpha = if (enabled) 1f else 0.45f
        if (active) {
            chip.setBackgroundResource(R.drawable.bg_mic_active)
            chip.setTextColor(ContextCompat.getColor(context, android.R.color.white))
        } else {
            chip.setBackgroundResource(R.drawable.bg_ai_chip)
            chip.setTextColor(ContextCompat.getColor(context, R.color.ai_chip_text))
            chip.text = context.getString(labelRes)
        }
    }

    fun onStartInput(info: EditorInfo?) {
        editorInfo = info
        if (!shiftLocked) {
            shiftOn = false
            forceLowercase = false
        }
        updateCapsFromEditor(refresh = true)
    }

    /** Cursor or selection moved — re-derive automatic capitalization. */
    fun onSelectionUpdated() {
        if (shiftLocked || forceLowercase || shiftOn) {
            // Manual shift state still wins until the next character commit.
            // Still refresh autoCaps so we are ready after override clears.
            autoCaps = InputEditing.cursorWantsCaps(callbacks.inputConnection(), editorInfo)
            return
        }
        updateCapsFromEditor(refresh = true)
    }

    /**
     * Full recreate of key views. Only for layout changes (letters ↔ symbols).
     */
    private fun rebuildLayout() {
        keyPreview.dismiss()
        boundKeys.clear()
        val rows = if (symbolsMode) KeyDefinitions.symbols else KeyDefinitions.letters
        val containers = listOf(
            binding.row1,
            binding.row2,
            binding.row3,
            binding.row4,
            binding.row5
        )
        containers.forEach { it.removeAllViews() }

        rows.forEachIndexed { index, row ->
            if (index >= containers.size) return@forEachIndexed
            val container = containers[index]
            row.forEach { spec ->
                container.addView(createKeyView(spec))
            }
        }
    }

    /**
     * In-place update of labels and shift styling. Keeps views attached so an
     * in-progress second touch is not cancelled by removeAllViews().
     */
    private fun refreshKeyAppearance() {
        for (bound in boundKeys) {
            applyKeyAppearance(bound.view, bound.spec)
        }
    }

    private fun updateCapsFromEditor(refresh: Boolean) {
        val wants = InputEditing.cursorWantsCaps(callbacks.inputConnection(), editorInfo)
        val appearanceChanged = autoCaps != wants ||
            (refresh && !shiftLocked && !forceLowercase && !shiftOn)
        autoCaps = wants
        if (appearanceChanged) {
            refreshKeyAppearance()
        }
    }

    private fun afterTextChanged() {
        if (!shiftLocked) {
            shiftOn = false
            forceLowercase = false
        }
        updateCapsFromEditor(refresh = true)
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun createKeyView(spec: KeySpec): View {
        if (spec.type == KeyType.SPACER) {
            return View(context).apply {
                val height = context.resources.getDimensionPixelSize(R.dimen.key_height)
                val margin = context.resources.getDimensionPixelSize(R.dimen.key_margin)
                layoutParams = LinearLayout.LayoutParams(0, height, spec.weight).also {
                    it.setMargins(margin, margin, margin, margin)
                }
                isClickable = false
                importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
            }
        }

        val key = TextView(context)
        key.gravity = Gravity.CENTER
        key.setTextSize(
            TypedValue.COMPLEX_UNIT_SP,
            when (spec.type) {
                KeyType.SPACE -> 13f
                KeyType.SYMBOLS, KeyType.ABC -> 14f
                KeyType.GLOBE -> 16f
                else -> 18f
            }
        )
        key.typeface = if (spec.type == KeyType.SPACE) Typeface.DEFAULT else Typeface.DEFAULT_BOLD

        val height = context.resources.getDimensionPixelSize(R.dimen.key_height)
        val margin = context.resources.getDimensionPixelSize(R.dimen.key_margin)
        val params = LinearLayout.LayoutParams(0, height, spec.weight)
        params.setMargins(margin, margin, margin, margin)
        key.layoutParams = params

        applyKeyAppearance(key, spec)

        when (spec.type) {
            KeyType.DELETE -> key.setOnTouchListener(RepeatDeleteListener())
            KeyType.CHARACTER, KeyType.PERIOD -> {
                key.setOnTouchListener(PreviewKeyTouchListener(spec))
            }
            else -> key.setOnClickListener {
                key.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                onKey(spec)
            }
        }
        if (spec.type == KeyType.SHIFT) {
            key.setOnLongClickListener {
                toggleCapsLock()
                true
            }
        }

        boundKeys += BoundKey(spec, key)
        return key
    }

    private fun applyKeyAppearance(key: TextView, spec: KeySpec) {
        val label = displayLabel(spec)
        if (key.text?.toString() != label) {
            key.text = label
        }

        val shiftKeyActive = spec.type == KeyType.SHIFT &&
            (shiftLocked || (!forceLowercase && (shiftOn || autoCaps)))
        val background = when {
            shiftKeyActive -> R.drawable.bg_key_shift_active
            spec.special -> R.drawable.bg_key_special
            else -> R.drawable.bg_key
        }
        if (key.getTag(BG_TAG) as? Int != background) {
            key.setBackgroundResource(background)
            key.setTag(BG_TAG, background)
        }

        val textColor = when {
            shiftKeyActive -> R.color.key_shift_active
            spec.type == KeyType.SPACE -> R.color.key_text_muted
            else -> R.color.key_text
        }
        key.setTextColor(ContextCompat.getColor(context, textColor))
    }

    private fun displayLabel(spec: KeySpec): String {
        return when {
            spec.type == KeyType.CHARACTER && !symbolsMode &&
                spec.label.length == 1 && spec.label[0].isLetter() -> {
                if (lettersActive) spec.label.uppercase() else spec.label.lowercase()
            }
            else -> spec.label
        }
    }

    private fun previewLabelFor(spec: KeySpec): String {
        return when (spec.type) {
            KeyType.PERIOD -> "."
            KeyType.CHARACTER -> {
                val raw = spec.output
                if (!symbolsMode && raw.length == 1 && raw[0].isLetter()) {
                    if (lettersActive) raw.uppercase() else raw.lowercase()
                } else {
                    displayLabel(spec)
                }
            }
            else -> displayLabel(spec)
        }
    }

    private fun toggleCapsLock() {
        val locked = !shiftLocked
        shiftLocked = locked
        shiftOn = locked
        forceLowercase = false
        if (!locked) {
            updateCapsFromEditor(refresh = true)
        } else {
            refreshKeyAppearance()
        }
    }

    private fun toggleShift() {
        if (shiftLocked) {
            shiftLocked = false
            shiftOn = false
            forceLowercase = false
            updateCapsFromEditor(refresh = true)
            return
        }
        if (lettersActive) {
            // Turn off for the next character even if the editor wants caps.
            shiftOn = false
            forceLowercase = true
            refreshKeyAppearance()
        } else {
            shiftOn = true
            forceLowercase = false
            refreshKeyAppearance()
        }
    }

    private fun onKey(spec: KeySpec) {
        val ic = callbacks.inputConnection()
        try {
            when (spec.type) {
                KeyType.CHARACTER, KeyType.PERIOD -> {
                    if (ic == null) return
                    val raw = if (spec.type == KeyType.PERIOD) "." else spec.output
                    val text = if (!symbolsMode && raw.length == 1 && raw[0].isLetter()) {
                        if (lettersActive) raw.uppercase() else raw.lowercase()
                    } else {
                        raw
                    }
                    ic.commitText(text, 1)
                    afterTextChanged()
                }
                KeyType.SPACE -> {
                    ic?.commitText(" ", 1)
                    afterTextChanged()
                }
                KeyType.DELETE -> deleteBackward()
                KeyType.ENTER -> {
                    if (ic == null) return
                    InputEditing.performEnter(ic, editorInfo)
                    afterTextChanged()
                }
                KeyType.SHIFT -> toggleShift()
                KeyType.SYMBOLS -> {
                    symbolsMode = true
                    rebuildLayout()
                }
                KeyType.ABC -> {
                    symbolsMode = false
                    rebuildLayout()
                }
                KeyType.GLOBE -> showInputMethodPicker()
                KeyType.SPACER -> Unit
            }
        } catch (_: Throwable) {
            // Never let a single keypress crash the IME process.
        }
    }

    private fun deleteBackward() {
        val ic = callbacks.inputConnection() ?: return
        InputEditing.deleteBackward(ic)
        afterTextChanged()
    }

    private inner class PreviewKeyTouchListener(
        private val spec: KeySpec
    ) : View.OnTouchListener {
        override fun onTouch(v: View, event: MotionEvent): Boolean {
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    v.isPressed = true
                    v.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                    keyPreview.show(v, previewLabelFor(spec))
                    return true
                }
                MotionEvent.ACTION_MOVE -> {
                    val inside = event.x >= 0 && event.x <= v.width &&
                        event.y >= 0 && event.y <= v.height
                    if (!inside) {
                        keyPreview.dismiss()
                        v.isPressed = false
                    }
                    return true
                }
                MotionEvent.ACTION_UP -> {
                    val inside = event.x >= 0 && event.x <= v.width &&
                        event.y >= 0 && event.y <= v.height
                    keyPreview.dismiss()
                    v.isPressed = false
                    if (inside) {
                        onKey(spec)
                    }
                    return true
                }
                MotionEvent.ACTION_CANCEL -> {
                    keyPreview.dismiss()
                    v.isPressed = false
                    return true
                }
            }
            return false
        }
    }

    companion object {
        private val BG_TAG = R.id.keyboardRoot
    }

    private inner class RepeatDeleteListener : View.OnTouchListener {
        private var repeating = false
        private val handler = Handler(Looper.getMainLooper())
        private val repeatRunnable = object : Runnable {
            override fun run() {
                if (!repeating) return
                deleteBackward()
                handler.postDelayed(this, 50L)
            }
        }

        override fun onTouch(v: View, event: MotionEvent): Boolean {
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    repeating = true
                    v.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                    deleteBackward()
                    handler.postDelayed(repeatRunnable, 400L)
                    return true
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    repeating = false
                    handler.removeCallbacks(repeatRunnable)
                    return true
                }
            }
            return false
        }
    }
}
