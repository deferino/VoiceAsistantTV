package com.voiceasistanttv.stt

import android.app.Activity
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.os.SystemClock
import android.view.KeyEvent
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.widget.LinearLayout
import android.widget.TextView

/**
 * Shows which key code each remote key arrives with.
 * If nothing shows up here when you press the assistant/microphone key, the system is not delivering the key to apps at all
 * (in that case we take the key over by being the default assistant). Press Back twice to exit.
 */
class KeyTestActivity : Activity() {
    private lateinit var tv: TextView
    private val lines = ArrayList<String>()
    private var lastBack = 0L

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.setBackgroundDrawable(GradientDrawable(GradientDrawable.Orientation.TL_BR, intArrayOf(Ink.BG_TOP, Ink.BG)))
        val root = LinearLayout(this)
        root.orientation = LinearLayout.VERTICAL
        root.setPadding(dp(48), dp(32), dp(48), dp(28))
        root.addView(label(Lang.s(R.string.keytest_title), 26f, Ink.TEXT, MEDIUM))
        root.addView(label(Lang.s(R.string.keytest_line1), 15.5f, Ink.DIM, null, 2).apply { setPadding(0, dp(4), 0, 0) })
        root.addView(label(Lang.s(R.string.keytest_line2), 15.5f, Ink.DIM, null, 2).apply { setPadding(0, dp(2), 0, dp(14)) })
        tv = label("", 17f, Ink.TEXT, Typeface.MONOSPACE, MAX_LINES)
        tv.setPadding(dp(20), dp(16), dp(20), dp(16))
        tv.background = rounded(Ink.SURFACE, 19)
        root.addView(tv, LinearLayout.LayoutParams(MATCH_PARENT, 0, 1f))
        setContentView(root)
        render()
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0) {
            if (event.keyCode == KeyEvent.KEYCODE_BACK) {
                val now = SystemClock.uptimeMillis()
                if (now - lastBack < 800L) {
                    finish()
                    return true
                }
                lastBack = now
            }
            lines.add(
                0,
                Lang.s(R.string.keytest_line, KeyEvent.keyCodeToString(event.keyCode), event.keyCode, event.scanCode, event.deviceId)
            )
            while (lines.size > MAX_LINES) lines.removeAt(lines.size - 1)
            render()
        }
        return true
    }

    private fun render() {
        tv.text = lines.joinToString("\n")
    }

    private companion object {
        const val MAX_LINES = 14
    }
}
