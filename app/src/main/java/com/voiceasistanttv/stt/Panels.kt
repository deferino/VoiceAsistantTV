package com.voiceasistanttv.stt

import android.app.Activity
import android.app.Dialog
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.text.InputType
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.view.WindowManager
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

/** Radio dot or check box at the end of an option row. Follows the focus state of its row. */
class MarkView(ctx: Context, private val round: Boolean) : View(ctx) {
    var checked = false
        set(v) {
            field = v
            invalidate()
        }
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)

    init {
        isDuplicateParentStateEnabled = true
    }

    override fun drawableStateChanged() {
        super.drawableStateChanged()
        invalidate()
    }

    override fun onDraw(c: Canvas) {
        val s = minOf(width, height).toFloat()
        val focused = drawableState.contains(android.R.attr.state_focused)
        val on = if (focused) Ink.ON_FOCUS else Ink.ACCENT
        val line = s * 0.1f
        p.color = if (checked) on else if (focused) Ink.ON_FOCUS_DIM else Ink.FAINT
        p.style = if (checked && !round) Paint.Style.FILL else Paint.Style.STROKE
        p.strokeWidth = line
        val r = if (round) s / 2f else s * 0.24f
        c.drawRoundRect(line, line, s - line, s - line, r, r, p)
        if (!checked) return
        if (round) {
            p.style = Paint.Style.FILL
            c.drawCircle(s / 2f, s / 2f, s * 0.24f, p)
        } else {
            p.style = Paint.Style.STROKE
            p.strokeCap = Paint.Cap.ROUND
            p.strokeWidth = s * 0.12f
            p.color = if (focused) Ink.FOCUS else Ink.ON_ACCENT
            c.drawLine(s * 0.28f, s * 0.52f, s * 0.44f, s * 0.68f, p)
            c.drawLine(s * 0.44f, s * 0.68f, s * 0.73f, s * 0.35f, p)
        }
    }
}

/** A [QrCode] on white, with the white margin that cameras need. Every module covers the same number of whole pixels. */
class QrView(ctx: Context, text: String, private val moduleDp: Float) : View(ctx) {
    private val modules = QrCode.encode(text)
    private val p = Paint()
    private val step get() = Math.round(moduleDp * resources.displayMetrics.density)

    override fun onMeasure(w: Int, h: Int) = ((QrCode.SIZE + 2 * MARGIN) * step).let { setMeasuredDimension(it, it) }

    override fun onDraw(c: Canvas) {
        p.color = Color.WHITE
        c.drawRect(0f, 0f, width.toFloat(), height.toFloat(), p)
        p.color = Color.BLACK
        for (row in 0 until QrCode.SIZE) for (col in 0 until QrCode.SIZE) {
            if (!modules[row][col]) continue
            val x = ((col + MARGIN) * step).toFloat()
            val y = ((row + MARGIN) * step).toFloat()
            c.drawRect(x, y, x + step, y + step, p)
        }
    }

    private companion object {
        const val MARGIN = 4
    }
}

/** Dialogs of the settings screen: a panel that slides in from the right edge. Back closes it without a change. */
object Panels {
    private const val PANEL_DP = 420

    private class Shell(val dialog: Dialog, val body: LinearLayout, val scroll: ScrollView, val footer: LinearLayout)

    private fun shell(act: Activity, title: String): Shell {
        val panel = LinearLayout(act)
        panel.orientation = LinearLayout.VERTICAL
        panel.setPadding(act.dp(24), act.dp(30), act.dp(24), act.dp(24))
        val r = act.dp(24).toFloat()
        panel.background = GradientDrawable().apply {
            setColor(Ink.PANEL)
            cornerRadii = floatArrayOf(r, r, 0f, 0f, 0f, 0f, r, r)
        }
        panel.addView(act.label(title, 21f, Ink.TEXT, MEDIUM, 3).apply { setPadding(act.dp(14), 0, act.dp(14), act.dp(14)) })

        val body = LinearLayout(act)
        body.orientation = LinearLayout.VERTICAL
        val scroll = ScrollView(act)
        scroll.isVerticalScrollBarEnabled = false
        scroll.isVerticalFadingEdgeEnabled = true
        scroll.setFadingEdgeLength(act.dp(28))
        scroll.addView(body, FrameLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
        panel.addView(scroll, LinearLayout.LayoutParams(MATCH_PARENT, 0, 1f))

        val footer = LinearLayout(act)
        footer.orientation = LinearLayout.HORIZONTAL
        footer.gravity = Gravity.CENTER_VERTICAL
        footer.setPadding(act.dp(6), act.dp(14), 0, 0)
        panel.addView(footer, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))

        val root = FrameLayout(act)
        root.addView(panel, FrameLayout.LayoutParams(act.dp(PANEL_DP), MATCH_PARENT, Gravity.END))

        val d = Dialog(act, android.R.style.Theme_Material_NoActionBar)
        d.setContentView(root)
        d.window?.let {
            it.setBackgroundDrawable(ColorDrawable(Ink.SCRIM)) // on the window, so it also covers the area behind the keyboard
            it.setLayout(MATCH_PARENT, MATCH_PARENT)
            it.setWindowAnimations(android.R.style.Animation_Toast) // a plain fade; the panel itself slides
        }
        panel.translationX = act.dp(48).toFloat()
        panel.animate().translationX(0f).setDuration(170L).start()
        return Shell(d, body, scroll, footer)
    }

    private fun Shell.button(act: Activity, text: String, onPick: () -> Unit): TextView {
        val b = act.pillButton(text, onPick)
        footer.addView(b, LinearLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT).apply { marginEnd = act.dp(10) })
        return b
    }

    private fun option(act: Activity, text: String, mark: MarkView, onPick: () -> Unit): LinearLayout {
        val row = LinearLayout(act)
        row.orientation = LinearLayout.HORIZONTAL
        row.gravity = Gravity.CENTER_VERTICAL
        row.minimumHeight = act.dp(46)
        row.setPadding(act.dp(14), act.dp(8), act.dp(14), act.dp(8))
        row.isFocusable = true
        row.isClickable = true
        row.background = act.focusDrawable(Color.TRANSPARENT)
        val t = act.label(text, 16f, Ink.TEXT, null, 3)
        t.setTextColor(focusText(Ink.TEXT))
        t.isDuplicateParentStateEnabled = true
        row.addView(t, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
        row.addView(mark, LinearLayout.LayoutParams(act.dp(20), act.dp(20)).apply { marginStart = act.dp(12) })
        row.setOnClickListener { onPick() }
        return row
    }

    private fun rowLp(act: Activity) =
        LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { setMargins(0, act.dp(2), 0, act.dp(2)) }

    /** One of [items]; picking closes the panel. */
    fun choose(act: Activity, title: String, items: List<String>, selected: Int, onPick: (Int) -> Unit) {
        val s = shell(act, title)
        items.forEachIndexed { i, text ->
            val mark = MarkView(act, true)
            mark.checked = i == selected
            s.body.addView(option(act, text, mark) {
                s.dialog.dismiss()
                onPick(i)
            }, rowLp(act))
        }
        s.footer.addView(act.label(Lang.s(R.string.panel_hint), 13f, Ink.FAINT).apply { setPadding(act.dp(8), 0, 0, 0) })
        s.dialog.show()
        s.body.getChildAt(selected.coerceIn(0, maxOf(0, items.size - 1)))?.requestFocus()
    }

    /** Check list with an all / none button. [onSave] gets the new state of every row. */
    fun checkList(act: Activity, title: String, items: List<String>, checked: BooleanArray, onSave: (BooleanArray) -> Unit) {
        val s = shell(act, title)
        val state = checked.copyOf()
        val marks = ArrayList<MarkView>()
        val save = s.button(act, Lang.s(R.string.btn_save)) {
            s.dialog.dismiss()
            onSave(state)
        }
        lateinit var refresh: () -> Unit
        val toggle = s.button(act, "") {
            val on = !state.all { it }
            for (i in state.indices) {
                state[i] = on
                marks[i].checked = on
            }
            refresh()
        }
        refresh = { toggle.text = Lang.s(if (state.all { it }) R.string.apps_clear_all else R.string.apps_select_all) }
        items.forEachIndexed { i, text ->
            val mark = MarkView(act, false)
            mark.checked = state[i]
            marks.add(mark)
            s.body.addView(option(act, text, mark) {
                state[i] = !state[i]
                mark.checked = state[i]
                refresh()
            }.also { row ->
                // A long list: Right jumps to Save instead of scrolling all the way down.
                row.setOnKeyListener { _, key, e ->
                    if (key != KeyEvent.KEYCODE_DPAD_RIGHT) return@setOnKeyListener false
                    if (e.action == KeyEvent.ACTION_DOWN) save.requestFocus()
                    true
                }
            }, rowLp(act))
        }
        s.footer.addView(act.label(Lang.s(R.string.panel_hint_list), 13f, Ink.FAINT))
        refresh()
        s.dialog.show()
        s.body.getChildAt(0)?.requestFocus()
    }

    fun message(act: Activity, title: String, text: String) = ask(act, title, text, listOf(Lang.s(R.string.btn_ok) to {}))

    /** A text with one or more buttons; the first one is focused. Every button closes the panel. */
    fun ask(act: Activity, title: String, text: String, buttons: List<Pair<String, () -> Unit>>) {
        val s = shell(act, title)
        s.body.addView(messageText(act, text))
        val views = buttons.map { (label, onPick) ->
            s.button(act, label) {
                s.dialog.dismiss()
                onPick()
            }
        }
        s.dialog.show()
        views[0].requestFocus()
    }

    private fun messageText(act: Activity, text: String): TextView {
        val t = act.label(text, 16f, Ink.DIM, null, Int.MAX_VALUE)
        t.ellipsize = null
        t.setLineSpacing(0f, 1.2f)
        t.setPadding(act.dp(14), 0, act.dp(14), 0)
        return t
    }

    /** A panel whose text changes while something is going on. */
    class Progress(private val dialog: Dialog, private val view: TextView) {
        fun text(text: String) {
            view.text = text
        }

        fun dismiss() = dialog.dismiss()
    }

    /** A picture between two texts; stays until the user or the caller closes it, and the screen does not go dark meanwhile. */
    fun picture(act: Activity, title: String, above: String, picture: View, below: CharSequence, onClosed: () -> Unit): Progress {
        val s = shell(act, title)
        s.body.addView(messageText(act, above))
        s.body.addView(picture, LinearLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT).apply {
            setMargins(act.dp(14), act.dp(10), act.dp(14), act.dp(10))
        })
        val view = messageText(act, "")
        view.text = below
        s.body.addView(view)
        val close = s.button(act, Lang.s(R.string.btn_close)) { s.dialog.dismiss() }
        s.dialog.window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        s.dialog.setOnDismissListener { onClosed() }
        s.dialog.show()
        close.requestFocus()
        return Progress(s.dialog, view)
    }

    /** "Working..." panel that Back does not close; the caller dismisses it. */
    fun busy(act: Activity, title: String, text: String): Progress {
        val s = shell(act, title)
        val view = messageText(act, text)
        s.body.addView(view)
        s.dialog.setCancelable(false)
        s.dialog.show()
        return Progress(s.dialog, view)
    }

    fun input(act: Activity, title: String, initial: String, secret: Boolean, onSave: (String) -> Unit) {
        val s = shell(act, title)
        val et = EditText(act)
        et.setText(initial)
        et.setSingleLine()
        et.inputType = InputType.TYPE_CLASS_TEXT or
                (if (secret) InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS or InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD
                else InputType.TYPE_TEXT_VARIATION_URI)
        et.setSelection(et.text.length)
        et.textSize = 17f
        et.setTextColor(Ink.TEXT)
        et.setPadding(act.dp(16), act.dp(12), act.dp(16), act.dp(12))
        // A text field keeps its dark fill when focused (the typed text stays light); only the frame lights up.
        et.background = act.cardDrawable()
        s.body.addView(et, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
        s.button(act, Lang.s(R.string.btn_save)) {
            s.dialog.dismiss()
            onSave(et.text.toString().trim())
        }
        s.button(act, Lang.s(R.string.btn_cancel)) { s.dialog.dismiss() }
        s.dialog.window?.setSoftInputMode(
            WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE or WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE
        )
        s.dialog.show()
        et.requestFocus()
    }
}
