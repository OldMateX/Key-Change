package io.github.oldmatex.keychange

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.StateListDrawable
import android.view.Gravity
import android.view.ViewGroup
import android.widget.Button

/**
 * Look-and-feel helpers. Key Change is strictly black and white (it is made for e-ink screens, where
 * grey shades look muddy), so every control is drawn the same way: pure white inside, a solid black outline,
 * black text. While pressed, the colours invert (black fill, white text) so a tap is visible without animation.
 */
object UiStyle {

    /** Outline thickness in dp. */
    private const val OUTLINE_DP = 2

    /** Corner radius in dp. */
    private const val CORNER_DP = 6

    /** A rounded rectangle with the given fill and a black outline. */
    private fun box(context: Context, fill: Int): GradientDrawable {
        val density = context.resources.displayMetrics.density
        return GradientDrawable().apply {
            setColor(fill)
            cornerRadius = CORNER_DP * density
            setStroke((OUTLINE_DP * density).toInt().coerceAtLeast(1), Color.BLACK)
        }
    }

    /**
     * Turns [button] into a pure white, black-outlined, full-width button with left-aligned black text.
     * Pressed = black fill with white text. Returns the same button so it can be chained.
     */
    fun outline(context: Context, button: Button): Button {
        val density = context.resources.displayMetrics.density
        button.background = StateListDrawable().apply {
            addState(intArrayOf(android.R.attr.state_pressed), box(context, Color.BLACK))
            addState(intArrayOf(), box(context, Color.WHITE))
        }
        button.setTextColor(
            ColorStateList(
                arrayOf(intArrayOf(android.R.attr.state_pressed), intArrayOf()),
                intArrayOf(Color.WHITE, Color.BLACK),
            ),
        )
        button.stateListAnimator = null // no elevation shadow: that is the grey haze on e-ink
        button.isAllCaps = false
        button.gravity = Gravity.CENTER_VERTICAL or Gravity.START
        val pad = (12 * density).toInt()
        button.setPadding(pad, pad, pad, pad)
        val margin = (4 * density).toInt()
        button.layoutParams = ViewGroup.MarginLayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT,
        ).apply { setMargins(0, margin, 0, margin) }
        return button
    }
}
