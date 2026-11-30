package com.azureaikeyboard.ime

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.graphics.Typeface
import android.util.TypedValue
import android.view.Gravity
import android.view.KeyEvent
import android.view.LayoutInflater
import android.view.MotionEvent
import android.view.View
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputConnection
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.content.ContextCompat
import com.azureaikeyboard.R
import com.azureaikeyboard.databinding.KeyboardViewBinding
import com.azureaikeyboard.ui.SettingsActivity

class KeyboardController(
    private val context: Context,
    private val callbacks: Callbacks
) {

    interface Callbacks {
        fun inputConnection(): InputConnection?
        fun onFixGrammar()
        fun onFormSentence()
        fun onVoiceToggle()
        fun isBusy(): Boolean
    }

    private val binding: KeyboardViewBinding =
        KeyboardViewBinding.inflate(LayoutInflater.from(context))

    val view: View get() = binding.root

    private var shiftOn = false
    private var shiftLocked = false
    private var symbolsMode = false
    private var capsAfterSentence = true

    init {
        binding.btnFixGrammar.setOnClickListener { if (!callbacks.isBusy()) callbacks.onFixGrammar() }
        binding.btnFormSentence.setOnClickListener { if (!callbacks.isBusy()) callbacks.onFormSentence() }
        binding.btnVoice.setOnClickListener { callbacks.onVoiceToggle() }
        binding.btnSettings.setOnClickListener {
            val appContext = context.applicationContext
            val intent = Intent(appContext, SettingsActivity::class.java).apply {
                addFlags(
                    Intent.FLAG_ACTIVITY_NEW_TASK or
                        Intent.FLAG_ACTIVITY_CLEAR_TOP or
                        Intent.FLAG_ACTIVITY_REORDER_TO_FRONT
                )
            }
            appContext.startActivity(intent)
        }
        renderKeys()
        setStatus(context.getString(R.string.status_ready), isError = false)
    }

    fun setStatus(message: String, isError: Boolean) {
        binding.statusText.text = message
        binding.statusText.setTextColor(
            ContextCompat.getColor(
                context,
                if (isError) R.color.status_error else R.color.ink_muted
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
            binding.btnVoice.setTextColor(ContextCompat.getColor(context, R.color.accent))
            binding.btnVoice.text = context.getString(R.string.action_voice)
        }
    }

    fun onStartInput(info: EditorInfo?) {
        // Fresh field: capitalize first letter.
        capsAfterSentence = true
        if (!shiftLocked) {
            shiftOn = true
            renderKeys()
        }
    }

    private fun renderKeys() {
        val rows = if (symbolsMode) KeyDefinitions.symbols else KeyDefinitions.letters
        val containers = listOf(binding.row1, binding.row2, binding.row3, binding.row4)
        containers.forEach { it.removeAllViews() }

        rows.forEachIndexed { index, row ->
            val container = containers[index]
            row.forEach { spec ->
                container.addView(createKeyView(spec))
            }
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun createKeyView(spec: KeySpec): TextView {
        val key = TextView(context)
        val label = when {
            spec.type == KeyType.CHARACTER && !symbolsMode -> {
                if (shiftOn || shiftLocked || capsAfterSentence) {
                    spec.label.uppercase()
                } else {
                    spec.label.lowercase()
                }
            }
            else -> spec.label
        }
        key.text = label
        key.gravity = Gravity.CENTER
        key.setTextColor(ContextCompat.getColor(context, R.color.key_text))
        key.setTextSize(TypedValue.COMPLEX_UNIT_SP, if (spec.type == KeyType.SPACE) 14f else 18f)
        key.typeface = Typeface.DEFAULT_BOLD
        key.setBackgroundResource(
            if (spec.special) R.drawable.bg_key_special else R.drawable.bg_key
        )
        val height = context.resources.getDimensionPixelSize(R.dimen.key_height)
        val margin = context.resources.getDimensionPixelSize(R.dimen.key_margin)
        val params = LinearLayout.LayoutParams(0, height, spec.weight)
        params.setMargins(margin, margin, margin, margin)
        key.layoutParams = params

        key.setOnClickListener { onKey(spec) }
        if (spec.type == KeyType.DELETE) {
            key.setOnTouchListener(RepeatDeleteListener())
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

    private fun onKey(spec: KeySpec) {
        val ic = callbacks.inputConnection() ?: return
        when (spec.type) {
            KeyType.CHARACTER, KeyType.PERIOD -> {
                val raw = if (spec.type == KeyType.PERIOD) "." else spec.output
                val text = if (!symbolsMode && raw.length == 1 && raw[0].isLetter()) {
                    if (shiftOn || shiftLocked || capsAfterSentence) raw.uppercase() else raw.lowercase()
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
                ic.commitText(" ", 1)
                if (capsAfterSentence && !shiftLocked) {
                    shiftOn = true
                    renderKeys()
                }
            }
            KeyType.DELETE -> {
                ic.deleteSurroundingText(1, 0)
            }
            KeyType.ENTER -> {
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
        }
    }

    private inner class RepeatDeleteListener : View.OnTouchListener {
        private var repeating = false
        private val handler = android.os.Handler(context.mainLooper)
        private val repeatRunnable = object : Runnable {
            override fun run() {
                if (!repeating) return
                callbacks.inputConnection()?.deleteSurroundingText(1, 0)
                handler.postDelayed(this, 50L)
            }
        }

        override fun onTouch(v: View, event: MotionEvent): Boolean {
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    repeating = true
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
