package com.voiceasistanttv.stt

import android.animation.ObjectAnimator
import android.animation.PropertyValuesHolder
import android.animation.StateListAnimator
import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.StateListDrawable
import android.os.SystemClock
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.widget.ScrollView
import android.widget.TextView

/** The colours of every screen. The focused item is the only light surface, so it is easy to find from the sofa. */
object Ink {
    const val BG_TOP = 0xFF141C22.toInt()
    const val BG = 0xFF0C1014.toInt()
    const val PANEL = 0xFF151D23.toInt()
    const val SURFACE = 0xFF1C252C.toInt()
    const val SURFACE_HI = 0xFF283640.toInt()
    const val SCRIM = 0xA6000000.toInt()

    const val TEXT = 0xFFF1F5F6.toInt()
    const val DIM = 0xFFA5B1BA.toInt()
    const val FAINT = 0xFF7C8993.toInt()

    const val FOCUS = 0xFFE6F2EE.toInt()
    const val ON_FOCUS = 0xFF0D1714.toInt()
    const val ON_FOCUS_DIM = 0xFF3F524C.toInt()

    const val ACCENT = 0xFF5FD3B2.toInt()
    const val ON_ACCENT = 0xFF08231B.toInt()
    const val ACCENT_SOFT = 0xFF1B3B33.toInt()
    const val WARN = 0xFFF3B760.toInt()
    const val ERROR = 0xFFF08578.toInt()
}

fun Context.dp(v: Int): Int = (v * resources.displayMetrics.density + 0.5f).toInt()

fun Context.rounded(color: Int, radiusDp: Int, strokeDp: Int = 0, strokeColor: Int = 0): GradientDrawable {
    val g = GradientDrawable()
    g.setColor(color)
    g.cornerRadius = dp(radiusDp).toFloat()
    if (strokeDp > 0) g.setStroke(dp(strokeDp), strokeColor)
    return g
}

private fun states(focused: GradientDrawable, selected: GradientDrawable?, normal: GradientDrawable): StateListDrawable {
    val s = StateListDrawable()
    s.addState(intArrayOf(android.R.attr.state_focused), focused)
    if (selected != null) s.addState(intArrayOf(android.R.attr.state_selected), selected)
    s.addState(intArrayOf(), normal)
    return s
}

/** Button/row background: a light fill when focused with the remote, a soft accent when selected. Pair with [focusText]. */
fun Context.focusDrawable(normal: Int = Ink.SURFACE_HI, radiusDp: Int = 14): StateListDrawable =
    states(rounded(Ink.FOCUS, radiusDp), rounded(Ink.ACCENT_SOFT, radiusDp), rounded(normal, radiusDp))

/** Background of a card with a picture: the picture stays readable, so focus is a light frame instead of a fill. */
fun Context.cardDrawable(radiusDp: Int = 14): StateListDrawable =
    states(rounded(Ink.SURFACE_HI, radiusDp, 2, Ink.FOCUS), null, rounded(Ink.SURFACE, radiusDp))

/** Text/icon colour that turns dark on the light focus fill. The view must duplicate its parent's state (or be focusable itself). */
fun focusText(normal: Int, focused: Int = Ink.ON_FOCUS, selected: Int = normal): ColorStateList = ColorStateList(
    arrayOf(intArrayOf(android.R.attr.state_focused), intArrayOf(android.R.attr.state_selected), intArrayOf()),
    intArrayOf(focused, selected, normal)
)

/** The focused card grows a little. */
fun View.growOnFocus(to: Float = 1.04f) {
    fun scale(v: Float) = ObjectAnimator.ofPropertyValuesHolder(
        this, PropertyValuesHolder.ofFloat(View.SCALE_X, v), PropertyValuesHolder.ofFloat(View.SCALE_Y, v)
    ).setDuration(130L)
    val a = StateListAnimator()
    a.addState(intArrayOf(android.R.attr.state_focused), scale(to))
    a.addState(intArrayOf(), scale(1f))
    stateListAnimator = a
}

val MEDIUM: Typeface by lazy { Typeface.create("sans-serif-medium", Typeface.NORMAL) }
val LIGHT: Typeface by lazy { Typeface.create("sans-serif-light", Typeface.NORMAL) }

fun Context.label(text: String, sp: Float, color: Int, face: Typeface? = null, lines: Int = 1): TextView {
    val t = TextView(this)
    t.text = text
    t.textSize = sp
    t.setTextColor(color)
    if (face != null) t.typeface = face
    t.maxLines = lines
    t.ellipsize = TextUtils.TruncateAt.END
    return t
}

/** Rounded button, focusable with the remote. */
fun Context.pillButton(text: String, onPick: () -> Unit): TextView {
    val b = label(text, 15f, Ink.TEXT, MEDIUM)
    b.setTextColor(focusText(Ink.TEXT))
    b.gravity = Gravity.CENTER
    b.setPadding(dp(20), dp(9), dp(20), dp(9))
    b.isFocusable = true
    b.isClickable = true
    b.background = focusDrawable(Ink.SURFACE_HI, 22)
    b.setOnClickListener { onPick() }
    return b
}

/** The microphone on the listening screen: a soft halo follows the voice; a check mark or "!" shows how it ended. */
class MicView(context: Context) : View(context) {
    enum class Mode { IDLE, LISTENING, PROCESSING, OK, ERROR }

    var mode: Mode = Mode.IDLE
        set(value) {
            field = value
            invalidate()
        }

    private var level = 0f
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val rect = RectF()

    fun setLevel(rms: Int) {
        val target = (Math.log(rms + 1.0) / Math.log(8000.0)).toFloat().coerceIn(0f, 1f)
        level = level * 0.6f + target * 0.4f
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        val cx = width / 2f
        val cy = height / 2f
        val r = minOf(width, height) * 0.31f
        val disc = when (mode) {
            Mode.LISTENING, Mode.OK -> Ink.ACCENT
            Mode.ERROR -> Ink.ERROR
            Mode.IDLE, Mode.PROCESSING -> Ink.SURFACE_HI
        }
        if (mode == Mode.LISTENING) {
            circle(canvas, cx, cy, r * (1.18f + 0.42f * level), disc, 38)
            circle(canvas, cx, cy, r * (1.08f + 0.22f * level), disc, 64)
        }
        circle(canvas, cx, cy, r, disc, 255)

        paint.color = if (disc == Ink.SURFACE_HI) Ink.TEXT else Ink.ON_ACCENT
        paint.strokeCap = Paint.Cap.ROUND
        paint.strokeWidth = r * 0.13f
        when (mode) {
            Mode.OK -> {
                canvas.drawLine(cx - r * 0.38f, cy + r * 0.02f, cx - r * 0.10f, cy + r * 0.30f, paint)
                canvas.drawLine(cx - r * 0.10f, cy + r * 0.30f, cx + r * 0.40f, cy - r * 0.28f, paint)
            }
            Mode.ERROR -> {
                canvas.drawLine(cx, cy - r * 0.42f, cx, cy + r * 0.10f, paint)
                canvas.drawCircle(cx, cy + r * 0.40f, r * 0.09f, paint)
            }
            else -> microphone(canvas, cx, cy, r)
        }
        if (mode == Mode.PROCESSING) {
            val a = r * 1.22f
            rect.set(cx - a, cy - a, cx + a, cy + a)
            paint.style = Paint.Style.STROKE
            paint.color = Ink.ACCENT
            paint.strokeWidth = r * 0.10f
            canvas.drawArc(rect, (SystemClock.uptimeMillis() % 1000L) / 1000f * 360f, 100f, false, paint)
            postInvalidateOnAnimation()
        }
    }

    private fun circle(canvas: Canvas, cx: Float, cy: Float, r: Float, color: Int, alpha: Int) {
        paint.style = Paint.Style.FILL
        paint.color = color
        paint.alpha = alpha
        canvas.drawCircle(cx, cy, r, paint)
    }

    private fun microphone(canvas: Canvas, cx: Float, cy: Float, r: Float) {
        val bw = r * 0.46f
        rect.set(cx - bw / 2, cy - r * 0.58f, cx + bw / 2, cy + r * 0.16f)
        canvas.drawRoundRect(rect, bw / 2, bw / 2, paint)
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = r * 0.10f
        rect.set(cx - r * 0.40f, cy - r * 0.46f, cx + r * 0.40f, cy + r * 0.34f)
        canvas.drawArc(rect, 10f, 160f, false, paint)
        canvas.drawLine(cx, cy + r * 0.34f, cx, cy + r * 0.56f, paint)
        paint.style = Paint.Style.FILL
    }
}

/** A scroll area that scrolls if its content is large but never exceeds the given height. */
class MaxHeightScrollView(context: Context, private val maxHeightPx: Int) : ScrollView(context) {
    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        super.onMeasure(widthMeasureSpec, View.MeasureSpec.makeMeasureSpec(maxHeightPx, View.MeasureSpec.AT_MOST))
    }
}
