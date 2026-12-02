package com.azureaikeyboard.ime

import android.content.Context
import android.graphics.Typeface
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.PopupWindow
import android.widget.TextView
import androidx.core.content.ContextCompat
import com.azureaikeyboard.R

/**
 * Samsung-style magnified key preview that appears above a pressed key.
 */
class KeyPreviewPopup(context: Context) {

    private val popupWidth = context.resources.getDimensionPixelSize(R.dimen.key_popup_width)
    private val popupHeight = context.resources.getDimensionPixelSize(R.dimen.key_popup_height)
    private val popupGap = context.resources.getDimensionPixelSize(R.dimen.key_popup_gap)

    private val label = TextView(context).apply {
        layoutParams = ViewGroup.LayoutParams(popupWidth, popupHeight)
        gravity = Gravity.CENTER
        setTextColor(ContextCompat.getColor(context, R.color.key_popup_text))
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 28f)
        typeface = Typeface.DEFAULT_BOLD
        setBackgroundResource(R.drawable.bg_key_popup)
        importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
    }

    private val popup = PopupWindow(
        label,
        popupWidth,
        popupHeight,
        false
    ).apply {
        isClippingEnabled = false
        isTouchable = false
        isFocusable = false
        elevation = 12f
        animationStyle = 0
    }

    fun show(anchor: View, text: String) {
        if (text.isBlank()) {
            dismiss()
            return
        }
        label.text = text
        if (!anchor.isAttachedToWindow) return

        val location = IntArray(2)
        anchor.getLocationInWindow(location)
        val x = location[0] + (anchor.width - popupWidth) / 2
        val y = location[1] - popupHeight - popupGap

        try {
            if (popup.isShowing) {
                popup.update(x, y, popupWidth, popupHeight)
            } else {
                popup.showAtLocation(anchor, Gravity.NO_GRAVITY, x, y)
            }
        } catch (_: Throwable) {
            // IME window may be tearing down; ignore.
        }
    }

    fun dismiss() {
        try {
            if (popup.isShowing) popup.dismiss()
        } catch (_: Throwable) {
            // Ignore.
        }
    }
}
