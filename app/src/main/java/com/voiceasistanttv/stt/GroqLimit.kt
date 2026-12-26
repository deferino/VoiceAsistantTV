package com.voiceasistanttv.stt

import android.os.SystemClock
import android.util.Log
import java.net.HttpURLConnection
import java.util.concurrent.ConcurrentHashMap

/**
 * Groq's free plan allows only so many requests per day *for each model* (100 when this was written). Remembers which model
 * has reached its limit and until when, so that another one is asked right away instead of failing first.
 */
object GroqLimit {
    private const val TAG = "VoiceTV"
    private const val HOST = "api.groq.com"
    private const val TURBO = "whisper-large-v3-turbo"
    private const val LARGE = "whisper-large-v3"
    private val until = ConcurrentHashMap<String, Long>()

    fun isGroq(baseUrl: String): Boolean = NetLog.host(baseUrl) == HOST

    fun reached(model: String): Boolean = SystemClock.elapsedRealtime() < (until[model] ?: 0L)

    /** The other speech model at Groq, with a limit of its own; null if there is none. */
    fun spare(baseUrl: String, model: String): String? = when {
        !isGroq(baseUrl) -> null
        model == TURBO -> LARGE
        model == LARGE -> TURBO
        else -> null
    }

    /** Call after every answer (reads the headers only). Logs numbers, never the key or any text. */
    fun note(conn: HttpURLConnection, code: Int, model: String) {
        val left = conn.getHeaderField("x-ratelimit-remaining-requests")
        if (left != null) Log.i(TAG, "limit: $left of ${conn.getHeaderField("x-ratelimit-limit-requests")} requests left ($model)")
        if (code == 429) {
            val wait = conn.getHeaderField("retry-after")?.toDoubleOrNull() ?: 30.0
            until[model] = SystemClock.elapsedRealtime() + (wait.coerceIn(1.0, 3600.0) * 1000).toLong()
            Log.w(TAG, "limit: reached for $model, wait ${wait.toInt()} s")
        } else until.remove(model)
    }
}
