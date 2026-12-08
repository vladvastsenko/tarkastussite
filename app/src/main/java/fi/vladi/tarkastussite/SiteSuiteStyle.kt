package fi.vladi.tarkastussite

import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.InsetDrawable
import android.graphics.drawable.RippleDrawable
import android.graphics.drawable.StateListDrawable
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.TextView

/** Site implementation of the visual tokens shared across Tarkastus Suite. */
internal object SiteSuiteStyle {
    const val CANVAS = 0xfff0f7f1.toInt()
    const val BRAND_BAR = 0xffe0f0e5.toInt()
    const val ENTRY_CANVAS = 0xfff1f5f3.toInt()
    const val APP_NAME = "Tarkastus Site"
    const val INK = 0xff1c302c.toInt()
    const val SECONDARY = 0xff465954.toInt()
    const val BORDER = 0xffd8e1dd.toInt()
    const val ACCENT = 0xff23655d.toInt()
    const val SELECTED = 0xffd2e9de.toInt()
    const val DANGER = 0xffa82727.toInt()
    const val DISABLED_BG = 0xffeaf0ed.toInt()
    const val DISABLED_INK = 0xff52615b.toInt()
    const val TOUCH = 48
    const val TILE = 64
    const val CORNER = 12
    const val SPACE = 8
    const val MAX_CONTENT = 760
    const val PANEL_COLUMNS_MIN = 412
    const val CALENDAR_CELL = 50 // 48dp touch plus two 1dp gutters

    enum class Action { SECONDARY, PRIMARY, DANGER }

    fun columns(width: Int, fontScale: Float): Int =
        if (width >= PANEL_COLUMNS_MIN && fontScale < 1.3f) 2 else 1

    fun View.dp(value: Int): Int = (value * resources.displayMetrics.density + .5f).toInt()

    private fun View.shape(fill: Int, stroke: Int? = null, radius: Int = CORNER, strokeWidth: Int = 1) =
        GradientDrawable().apply {
            setColor(fill)
            cornerRadius = dp(radius).toFloat()
            if (stroke != null) setStroke(dp(strokeWidth), stroke)
        }

    fun tile(view: View, selected: Boolean = false) {
        with(view) {
            background = RippleDrawable(
                ColorStateList.valueOf(0x2123655d),
                shape(if (selected) SELECTED else Color.WHITE, if (selected) ACCENT else BORDER),
                null,
            )
            elevation = dp(1).toFloat()
        }
    }

    fun brandBar(view: View) {
        with(view) { background = shape(BRAND_BAR) }
    }

    fun panel(view: View) {
        with(view) { background = shape(Color.WHITE, BORDER) }
    }

    fun field(view: View) {
        with(view) {
            background = StateListDrawable().apply {
                addState(intArrayOf(-android.R.attr.state_enabled), shape(DISABLED_BG, BORDER))
                addState(intArrayOf(android.R.attr.state_focused), shape(Color.WHITE, ACCENT, strokeWidth = 2))
                addState(intArrayOf(), shape(Color.WHITE, BORDER))
            }
        }
        view.minimumHeight = view.dp(TOUCH)
    }

    fun text(view: TextView, size: Float) {
        view.textSize = size
        view.setTextColor(if (size <= 14f) SECONDARY else INK)
        if (size >= 19f) view.setTypeface(null, Typeface.BOLD)
    }

    fun button(view: Button, role: Action = Action.SECONDARY, compact: Boolean = false) {
        with(view) {
            val fill = when (role) { Action.SECONDARY -> Color.WHITE; Action.PRIMARY -> ACCENT; Action.DANGER -> DANGER }
            val stroke = if (role == Action.SECONDARY) BORDER else fill
            val states = StateListDrawable().apply {
                addState(intArrayOf(-android.R.attr.state_enabled), shape(DISABLED_BG, BORDER))
                addState(intArrayOf(android.R.attr.state_focused), shape(fill, if (role == Action.SECONDARY) ACCENT else Color.WHITE, strokeWidth = 2))
                addState(intArrayOf(), shape(fill, stroke))
            }
            val inset = if (compact) 0 else dp(2)
            background = InsetDrawable(RippleDrawable(ColorStateList.valueOf(
                if (role == Action.SECONDARY) 0x2123655d else 0x30ffffff
            ), states, shape(Color.WHITE)), 0, inset, 0, inset)
            stateListAnimator = null
            setTextColor(ColorStateList(
                arrayOf(intArrayOf(-android.R.attr.state_enabled), intArrayOf()),
                intArrayOf(DISABLED_INK, if (role == Action.SECONDARY) INK else Color.WHITE),
            ))
            textSize = 16f
            isAllCaps = false
            gravity = if (compact) Gravity.CENTER else Gravity.START or Gravity.CENTER_VERTICAL
            minHeight = dp(TOUCH) + inset * 2
            minimumHeight = minHeight
            minWidth = dp(TOUCH)
            minimumWidth = minWidth
            setPaddingRelative(dp(if (compact) 2 else 12), dp(8), dp(if (compact) 2 else 12), dp(8))
        }
    }
}
