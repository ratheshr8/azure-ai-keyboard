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
import android.view.KeyEvent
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

class KeyboardController(
    baseContext: Context,
    private val callbacks: Callbacks
) {

    interface Callbacks {
        fun inputConnection(): InputConnection?
        fun onFixGrammar()
        fun onFormSentence()
        fun onVoiceToggle()
        fun isBusy(): Boolean
    }

    // IME service context is not themed; wrap so layout inflation never crashes on attrs.
    private val context: Context =
        ContextThemeWrapper(baseContext, R.style.Theme_AzureAiKeyboard_Keyboard)

    private val binding: KeyboardViewBinding =
        KeyboardViewBinding.inflate(LayoutInflater.from(context))

    val view: View get() = binding.root

    private val keyPreview = KeyPreviewPopup(context)

    private var shiftOn = false
    private var shiftLocked = false
    private var symbolsMode = false
    private var capsAfterSentence = true

    init {
        binding.btnFixGrammar.setOnClickListener {
            runCatching { if (!callbacks.isBusy()) callbacks.onFixGrammar() }
        }
        binding.btnFormSentence.setOnClickListener {
            runCatching { if (!callbacks.isBusy()) callbacks.onFormSentence() }
        }
        binding.btnVoice.setOnClickListener {
            runCatching { callbacks.onVoiceToggle() }
        }
        binding.btnSettings.setOnClickListener { openSettings() }
        binding.root.addOnAttachStateChangeListener(object : View.OnAttachStateChangeListener {
            override fun onViewAttachedToWindow(v: View) = Unit
            override fun onViewDetachedFromWindow(v: View) {
                keyPreview.dismiss()
            }
        })
        renderKeys()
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

    fun setListening(listening: Boolean) {
        if (listening) {
            binding.btnVoice.setBackgroundResource(R.drawable.bg_mic_active)
            binding.btnVoice.setTextColor(ContextCompat.getColor(context, android.R.color.white))
            binding.btnVoice.text = context.getString(R.string.status_listening)
        } else {
            binding.btnVoice.setBackgroundResource(R.drawable.bg_ai_chip)
            binding.btnVoice.setTextColor(ContextCompat.getColor(context, R.color.ai_chip_text))
            binding.btnVoice.text = context.getString(R.string.action_voice)
        }
    }

    fun onStartInput(info: EditorInfo?) {
        capsAfterSentence = true
        if (!shiftLocked) {
            shiftOn = true
            renderKeys()
        }
    }

    private fun renderKeys() {
        keyPreview.dismiss()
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
        val shiftActive = shiftOn || shiftLocked || capsAfterSentence
        val label = when {
            spec.type == KeyType.CHARACTER && !symbolsMode -> {
                if (shiftActive) spec.label.uppercase() else spec.label.lowercase()
            }
            else -> spec.label
        }
        key.text = label
        key.gravity = Gravity.CENTER
        key.setTextColor(
            ContextCompat.getColor(
                context,
                if (spec.type == KeyType.SPACE) R.color.key_text_muted else R.color.key_text
            )
        )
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

        val background = when {
            spec.type == KeyType.SHIFT && (shiftOn || shiftLocked) -> R.drawable.bg_key_shift_active
            spec.special -> R.drawable.bg_key_special
            else -> R.drawable.bg_key
        }
        key.setBackgroundResource(background)

        if (spec.type == KeyType.SHIFT && (shiftOn || shiftLocked)) {
            key.setTextColor(ContextCompat.getColor(context, R.color.key_shift_active))
        }

        val height = context.resources.getDimensionPixelSize(R.dimen.key_height)
        val margin = context.resources.getDimensionPixelSize(R.dimen.key_margin)
        val params = LinearLayout.LayoutParams(0, height, spec.weight)
        params.setMargins(margin, margin, margin, margin)
        key.layoutParams = params

        when (spec.type) {
            KeyType.DELETE -> key.setOnTouchListener(RepeatDeleteListener())
            KeyType.CHARACTER, KeyType.PERIOD -> {
                key.setOnTouchListener(PreviewKeyTouchListener(spec, label))
            }
            else -> key.setOnClickListener {
                key.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                onKey(spec)
            }
        }
        if (spec.type == KeyType.SHIFT) {
            key.setOnLongClickListener {
                shiftLocked = !shiftLocked
                shiftOn = shiftLocked
                renderKeys()
                true
            }
        }
        return key
    }

    private fun previewLabelFor(spec: KeySpec, visibleLabel: String): String {
        return when (spec.type) {
            KeyType.PERIOD -> "."
            KeyType.CHARACTER -> {
                val raw = spec.output
                if (!symbolsMode && raw.length == 1 && raw[0].isLetter()) {
                    if (shiftOn || shiftLocked || capsAfterSentence) raw.uppercase() else raw.lowercase()
                } else {
                    visibleLabel
                }
            }
            else -> visibleLabel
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
                        if (shiftOn || shiftLocked || capsAfterSentence) {
                            raw.uppercase()
                        } else {
                            raw.lowercase()
                        }
                    } else {
                        raw
                    }
                    ic.commitText(text, 1)
                    capsAfterSentence = text == "." || text == "!" || text == "?"
                    if (!shiftLocked) {
                        shiftOn = false
                    }
                    renderKeys()
                }
                KeyType.SPACE -> {
                    ic?.commitText(" ", 1)
                    if (capsAfterSentence && !shiftLocked) {
                        shiftOn = true
                        renderKeys()
                    }
                }
                KeyType.DELETE -> ic?.deleteSurroundingText(1, 0)
                KeyType.ENTER -> {
                    if (ic == null) return
                    val down = KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_ENTER)
                    val up = KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_ENTER)
                    val sent = ic.sendKeyEvent(down) && ic.sendKeyEvent(up)
                    if (!sent) {
                        ic.commitText("\n", 1)
                    }
                }
                KeyType.SHIFT -> {
                    if (shiftLocked) {
                        shiftLocked = false
                        shiftOn = false
                    } else {
                        shiftOn = !shiftOn
                    }
                    renderKeys()
                }
                KeyType.SYMBOLS -> {
                    symbolsMode = true
                    renderKeys()
                }
                KeyType.ABC -> {
                    symbolsMode = false
                    renderKeys()
                }
                KeyType.GLOBE -> showInputMethodPicker()
                KeyType.SPACER -> Unit
            }
        } catch (_: Throwable) {
            // Never let a single keypress crash the IME process.
        }
    }

    private inner class PreviewKeyTouchListener(
        private val spec: KeySpec,
        private val visibleLabel: String
    ) : View.OnTouchListener {
        override fun onTouch(v: View, event: MotionEvent): Boolean {
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    v.isPressed = true
                    v.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                    keyPreview.show(v, previewLabelFor(spec, visibleLabel))
                    return true
                }
                MotionEvent.ACTION_MOVE -> {
                    // Keep preview while finger stays roughly on the key.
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

    private inner class RepeatDeleteListener : View.OnTouchListener {
        private var repeating = false
        private val handler = Handler(Looper.getMainLooper())
        private val repeatRunnable = object : Runnable {
            override fun run() {
                if (!repeating) return
                callbacks.inputConnection()?.deleteSurroundingText(1, 0)
                handler.postDelayed(this, 50L)
            }
        }

        override fun onTouch(v: View, event: MotionEvent): Boolean {
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    repeating = true
                    v.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                    callbacks.inputConnection()?.deleteSurroundingText(1, 0)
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
