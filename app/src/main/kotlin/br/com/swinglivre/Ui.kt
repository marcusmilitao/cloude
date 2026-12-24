package br.com.swinglivre

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

object Palette {
    val background = Color.parseColor("#0E1512")
    val card = Color.parseColor("#1A2420")
    val line = Color.parseColor("#33423B")
    val text = Color.parseColor("#F2F5EE")
    val muted = Color.parseColor("#A3B1A9")
    val ball = Color.parseColor("#C8F04B")
    val warn = Color.parseColor("#FF8A5C")
}

const val MATCH = ViewGroup.LayoutParams.MATCH_PARENT
const val WRAP = ViewGroup.LayoutParams.WRAP_CONTENT

fun Context.dp(v: Number) = (v.toFloat() * resources.displayMetrics.density).toInt()

fun Context.column(block: LinearLayout.() -> Unit) = LinearLayout(this).apply {
    orientation = LinearLayout.VERTICAL
    block()
}

fun Context.scrolling(block: LinearLayout.() -> Unit) = ScrollView(this).apply {
    isFillViewport = true
    addView(column { setPadding(dp(20), dp(12), dp(20), dp(24)); block() }, MATCH, WRAP)
}

fun LinearLayout.text(value: String, size: Int = 16, color: Int = Palette.text, bold: Boolean = false, center: Boolean = false, top: Int = 0) =
    TextView(context).apply {
        text = value
        textSize = size.toFloat()
        setTextColor(color)
        if (bold) typeface = Typeface.DEFAULT_BOLD
        if (center) gravity = Gravity.CENTER_HORIZONTAL
    }.also { addView(it, LinearLayout.LayoutParams(MATCH, WRAP).apply { topMargin = context.dp(top) }) }

fun LinearLayout.title(value: String) = text(value, 28, bold = true)

private fun clickable(context: Context, fill: Int) = RippleDrawable(
    ColorStateList.valueOf(0x33FFFFFF),
    GradientDrawable().apply { setColor(fill); cornerRadius = context.dp(14).toFloat() }, null)

fun LinearLayout.card(heading: String, detail: String, onClick: (View) -> Unit) = context.column {
    background = clickable(context, Palette.card)
    setPadding(context.dp(18), context.dp(16), context.dp(18), context.dp(16))
    text(heading, 18, bold = true)
    text(detail, 14, Palette.muted, top = 2)
    setOnClickListener(onClick)
}.also { addView(it, LinearLayout.LayoutParams(MATCH, WRAP).apply { topMargin = context.dp(12) }) }

fun LinearLayout.button(label: String, primary: Boolean = true, onClick: (View) -> Unit) = TextView(context).apply {
    text = label
    textSize = 17f
    typeface = Typeface.DEFAULT_BOLD
    gravity = Gravity.CENTER
    minHeight = context.dp(54)
    setPadding(context.dp(16), 0, context.dp(16), 0)
    setTextColor(if (primary) Palette.background else Palette.text)
    background = clickable(context, if (primary) Palette.ball else Palette.card)
    setOnClickListener(onClick)
}.also { addView(it, LinearLayout.LayoutParams(MATCH, WRAP).apply { topMargin = context.dp(14) }) }

fun LinearLayout.space() = addView(View(context), LinearLayout.LayoutParams(MATCH, 0, 1f))

fun shotCount(n: Int) = if (n == 1) "1 golpe" else "%,d golpes".format(n)

fun speedColor(fraction: Double): Int =
    Color.HSVToColor(floatArrayOf((200 - 185 * fraction.coerceIn(0.0, 1.0)).toFloat(), 0.8f, 1f))
