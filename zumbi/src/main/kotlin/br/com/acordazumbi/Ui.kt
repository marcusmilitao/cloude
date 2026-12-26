package br.com.acordazumbi

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

object Palette {
    val background = Color.parseColor("#1E1442")
    val card = Color.parseColor("#36296B")
    val text = Color.WHITE
    val muted = Color.parseColor("#C5BBE8")
    val sun = Color.parseColor("#FFD34D")
    val ink = Color.parseColor("#2A1746")
    val worlds = listOf("#4F8A5A", "#2C7A66", "#8458BD", "#B5607F", "#4B4A9C").map(Color::parseColor)
}

const val MATCH = ViewGroup.LayoutParams.MATCH_PARENT
const val WRAP = ViewGroup.LayoutParams.WRAP_CONTENT

fun Context.dp(v: Number) = (v.toFloat() * resources.displayMetrics.density).toInt()

fun Context.column(block: LinearLayout.() -> Unit) = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; block() }
fun Context.scrolling(block: LinearLayout.() -> Unit) = ScrollView(this).apply {
    isFillViewport = true
    addView(column { setPadding(dp(20), dp(12), dp(20), dp(24)); block() }, MATCH, WRAP)
}

fun LinearLayout.row(top: Int = 0, block: LinearLayout.() -> Unit) = LinearLayout(context).apply { gravity = Gravity.CENTER; block() }
    .also { addView(it, LinearLayout.LayoutParams(MATCH, WRAP).apply { topMargin = context.dp(top) }) }

fun LinearLayout.text(value: String, size: Int = 16, color: Int = Palette.text, bold: Boolean = false, center: Boolean = false, top: Int = 0) =
    TextView(context).apply {
        text = value
        textSize = size.toFloat()
        setTextColor(color)
        if (bold) typeface = Typeface.DEFAULT_BOLD
        if (center) gravity = Gravity.CENTER_HORIZONTAL
    }.also { addView(it, LinearLayout.LayoutParams(MATCH, WRAP).apply { topMargin = context.dp(top) }) }

fun LinearLayout.title(value: String) = text(value, 28, Palette.sun, bold = true)

fun rounded(context: Context, fill: Int, radius: Int = 20, border: Int = 0) = GradientDrawable().apply {
    setColor(fill)
    cornerRadius = context.dp(radius).toFloat()
    if (border != 0) setStroke(context.dp(4), border)
}

fun pressable(context: Context, fill: Int, radius: Int = 20, border: Int = 0) =
    RippleDrawable(ColorStateList.valueOf(0x33FFFFFF), rounded(context, fill, radius, border), null)

fun LinearLayout.card(heading: String, detail: String, border: Int = 0, onClick: ((View) -> Unit)?) = context.column {
    background = pressable(context, Palette.card, border = border)
    setPadding(context.dp(18), context.dp(14), context.dp(18), context.dp(14))
    text(heading, 18, bold = true)
    text(detail, 14, Palette.muted, top = 2)
    if (onClick != null) setOnClickListener(onClick)
}.also { addView(it, LinearLayout.LayoutParams(MATCH, WRAP).apply { topMargin = context.dp(12) }) }

fun LinearLayout.button(label: String, primary: Boolean = true, onClick: (View) -> Unit) = TextView(context).apply {
    text = label
    textSize = 18f
    typeface = Typeface.DEFAULT_BOLD
    gravity = Gravity.CENTER
    minHeight = context.dp(56)
    setPadding(context.dp(16), context.dp(8), context.dp(16), context.dp(8))
    setTextColor(if (primary) Palette.ink else Palette.text)
    background = pressable(context, if (primary) Palette.sun else Palette.card, 28)
    setOnClickListener(onClick)
}.also { addView(it, LinearLayout.LayoutParams(MATCH, WRAP).apply { topMargin = context.dp(14) }) }

fun LinearLayout.space() = addView(View(context), LinearLayout.LayoutParams(MATCH, 0, 1f))

fun LinearLayout.avatar(player: Player, store: Store, height: Int) = ImageView(context).apply {
    setImageBitmap(AvatarArt.draw(player, store.face(player)))
    contentDescription = "Avatar de ${player.name}"
}.also { addView(it, LinearLayout.LayoutParams(MATCH, context.dp(height))) }

/** Só dispara se o dedo ficar parado nele: a mão que segura a espada encosta na tela o tempo todo. */
class HoldButton(context: Context, private val label: String, private val millis: Long, private val action: () -> Unit) : View(context) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER; typeface = Typeface.DEFAULT_BOLD }
    private val rect = RectF()
    private var since = 0L

    init {
        contentDescription = "$label. Segure para acionar."
        // Quem usa leitor de tela aciona com o toque duplo normal.
        setOnClickListener { action() }
    }

    override fun onMeasure(w: Int, h: Int) = setMeasuredDimension(MeasureSpec.getSize(w), context.dp(60))

    override fun onTouchEvent(e: MotionEvent): Boolean {
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> { since = e.eventTime; postDelayed(fire, millis); invalidate() }
            MotionEvent.ACTION_MOVE -> if (e.x < 0 || e.y < 0 || e.x > width || e.y > height) release()
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> release()
        }
        return true
    }

    private val fire = Runnable { if (since != 0L) { release(); action() } }
    private fun release() { since = 0L; removeCallbacks(fire); invalidate() }
    override fun onDetachedFromWindow() { release(); super.onDetachedFromWindow() }

    override fun onDraw(canvas: Canvas) {
        rect.set(0f, 0f, width.toFloat(), height.toFloat())
        val r = height / 2f
        paint.color = 0xE636296B.toInt()
        canvas.drawRoundRect(rect, r, r, paint)
        if (since != 0L) {
            val f = ((android.os.SystemClock.uptimeMillis() - since) / millis.toFloat()).coerceIn(0f, 1f)
            canvas.save()
            canvas.clipRect(0f, 0f, width * f, height.toFloat())
            paint.color = 0xFFFF9F3B.toInt()
            canvas.drawRoundRect(rect, r, r, paint)
            canvas.restore()
            postInvalidateOnAnimation()
        }
        paint.color = Color.WHITE
        paint.textSize = context.dp(17).toFloat().let { s -> paint.textSize = s; s * minOf(1f, (width - 2 * r) / paint.measureText(label).coerceAtLeast(1f)) }
        canvas.drawText(label, width / 2f, height / 2f - (paint.ascent() + paint.descent()) / 2, paint)
    }
}

fun LinearLayout.hold(label: String, millis: Long = 900, action: () -> Unit) = HoldButton(context, "Segure: $label", millis, action)
    .also { addView(it, LinearLayout.LayoutParams(MATCH, WRAP).apply { topMargin = context.dp(12) }) }
