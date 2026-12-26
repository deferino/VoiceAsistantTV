package com.voiceasistanttv.stt

import android.net.Uri
import android.util.Log
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale

/**
 * Client for the OpenAI-compatible `POST {baseUrl}/audio/transcriptions` and for Deepgram's `POST {baseUrl}/listen`.
 * The first works with Groq, OpenAI and your own OpenAI-compatible servers (faster-whisper-server, whisper.cpp server, etc.).
 * Uses only Android framework classes (no OkHttp etc.).
 */
object SttClient {
    /** Part of Groq's limit messages: " in organization `org_...` service tier `on_demand`". */
    private val ACCOUNT = Regex(" in organization \\S+( service tier \\S+)?")

    /** App names Deepgram should listen for on the assistant path. Nova-3 wants one `keyterm` per name, without weights. */
    private val KEYTERMS = listOf("BitChord", "Spotify", "SmartTube", "Nuvio")

    sealed class Result {
        /**
         * [language]: what the server heard ("turkish"), [noSpeech] / [logProb]: how sure it is that this is speech and that the
         * text is right (0..1, and 0 = certain .. -1 and below = guessing). Empty / 0 if the server does not tell.
         */
        class Ok(val text: String, val language: String = "", val noSpeech: Double = 0.0, val logProb: Double = 0.0) : Result()
        class Err(val message: String, val network: Boolean) : Result()
    }

    /** Handle of a cancellable call. */
    class Call {
        /** The connection of the running request; null when it is done, so that a late [cancel] cannot close a pooled socket. */
        @Volatile
        var conn: HttpURLConnection? = null

        @Volatile
        var cancelled = false
            private set

        fun cancel() {
            cancelled = true
            try {
                conn?.disconnect()
            } catch (_: Exception) {
            }
        }
    }

    /**
     * [language]: one code ("tr"), "" = let the server detect it, or several ("tr,en") = detect it, but only among these.
     * [Config.LANG_MULTI] = Turkish and English. [prompt]: hint text (Deepgram gets only the app names instead).
     */
    fun transcribe(
        wav: ByteArray,
        baseUrl: String,
        apiKey: String,
        model: String,
        language: String,
        prompt: String,
        call: Call = Call()
    ): Result {
        if (Config.isDeepgram) {
            val r = NetLog.timed(baseUrl) { deepgram(wav, baseUrl, apiKey, model, language, prompt, call) }
            if (r !is Result.Ok || !isMulti(language) || !misheard(r) || call.cancelled) return r
            // As below: once more, in one language.
            Log.i("VoiceTV", "stt: heard as ${r.language}, asking again in ${Lang.code()}")
            return NetLog.timed(baseUrl) { deepgram(wav, baseUrl, apiKey, model, Lang.code(), prompt, call) }
        }
        val codes = if (language == Config.LANG_MULTI) (if (Lang.code() == "tr") "tr,en" else "en,tr") else language
        val allowed = codes.split(',').map { it.trim() }.filter { it.isNotEmpty() }
        val single = allowed.singleOrNull() ?: ""
        val r = send(wav, baseUrl, apiKey, model, single, prompt, call)
        // A short word can be taken for a third language and written in it: ask again, in the first allowed language.
        if (allowed.size > 1 && r is Result.Ok && r.language.isNotBlank() && allowed.none { sameLanguage(it, r.language) }) {
            Log.i("VoiceTV", "stt: heard as ${r.language}, asking again in ${allowed[0]}")
            val again = send(wav, baseUrl, apiKey, model, allowed[0], prompt, call)
            if (again is Result.Ok) return again
        }
        return r
    }

    /** One request. If [model] has reached its limit at Groq, the other Whisper model answers instead (see GroqLimit). */
    private fun send(
        wav: ByteArray, baseUrl: String, apiKey: String, model: String, language: String, prompt: String, call: Call
    ): Result {
        val spare = GroqLimit.spare(baseUrl, model)
        if (spare == null || !GroqLimit.reached(model)) {
            val r = NetLog.timed(baseUrl) { transcribeImpl(wav, baseUrl, apiKey, model, language, prompt, call) }
            if (r is Result.Ok || spare == null || !GroqLimit.reached(model)) return r
        }
        return NetLog.timed(baseUrl) { transcribeImpl(wav, baseUrl, apiKey, spare, language, prompt, call) }
    }

    /** Servers answer with a code ("tr") or an English name ("Turkish"). */
    private fun sameLanguage(code: String, heard: String): Boolean =
        heard.equals(code, true) || heard.equals(Locale(code).getDisplayLanguage(Locale.ENGLISH), true)

    /** Only Whisper models at Groq / OpenAI are known to give the detailed answer (language, confidence). */
    private fun detailed(baseUrl: String, model: String): Boolean =
        model.startsWith("whisper") && NetLog.host(baseUrl).let { it == "api.groq.com" || it == "api.openai.com" }

    private fun transcribeImpl(
        wav: ByteArray,
        baseUrl: String,
        apiKey: String,
        model: String,
        language: String,
        prompt: String,
        call: Call
    ): Result {
        val boundary = "----VoiceTV" + System.currentTimeMillis()
        val body = ByteArrayOutputStream(wav.size + 1024)
        fun field(name: String, value: String) {
            body.write(
                ("--$boundary\r\nContent-Disposition: form-data; name=\"$name\"\r\n\r\n$value\r\n")
                    .toByteArray(Charsets.UTF_8)
            )
        }
        field("model", model)
        field("response_format", if (detailed(baseUrl, model)) "verbose_json" else "json")
        field("temperature", "0")
        if (language.isNotBlank()) field("language", language)
        if (prompt.isNotBlank()) field("prompt", prompt)
        body.write(
            ("--$boundary\r\nContent-Disposition: form-data; name=\"file\"; filename=\"audio.wav\"\r\n" +
                    "Content-Type: audio/wav\r\n\r\n").toByteArray(Charsets.UTF_8)
        )
        body.write(wav)
        body.write("\r\n--$boundary--\r\n".toByteArray(Charsets.UTF_8))
        return post(
            baseUrl.trim().trimEnd('/') + "/audio/transcriptions", "multipart/form-data; boundary=$boundary",
            if (apiKey.isBlank()) "" else "Bearer ${apiKey.trim()}", body.toByteArray(), model, call, ::parseOk
        )
    }

    private fun isMulti(language: String): Boolean = language.isBlank() || language == Config.LANG_MULTI || language.contains(',')

    /**
     * "multi" knows 55 languages and the hints only lean it towards two of them: short Turkish sentences came back as Persian
     * ("Thor Ragnarok" in Arabic letters), and unclear ones as an app name from the keyterms, repeated ("BitChord, BitChord, ...").
     */
    private fun misheard(r: Result.Ok): Boolean {
        val heard = r.language.split(',').filter { it.isNotBlank() }.map { it.substringBefore('-') }
        if (heard.isNotEmpty() && heard.none { it == "tr" || it == "en" }) return true
        if (r.text.any { it.isLetter() && Character.UnicodeScript.of(it.code) != Character.UnicodeScript.LATIN }) return true
        val words = r.text.split(Regex("[^\\p{L}\\p{N}]+")).filter { it.isNotEmpty() }
        return words.size > 1 && words.distinct().size == 1 && KEYTERMS.any { it.equals(words[0], true) }
    }

    /** One request to Deepgram: everything but the sound is in the address, the body is the WAV file as it is. */
    private fun deepgram(
        wav: ByteArray, baseUrl: String, key: String, model: String, language: String, prompt: String, call: Call
    ): Result {
        if (key.isBlank()) return Result.Err("${Lang.s(R.string.row_deepgram_key)}: ${Lang.s(R.string.not_set)}", false)
        val url = StringBuilder(baseUrl.trim().trimEnd('/')).append("/listen?model=")
            .append(Uri.encode(model.trim().ifEmpty { "nova-3" })).append("&smart_format=true")
        if (isMulti(language)) {
            // Hints are allowed only together with "multi".
            url.append("&language=multi&language_hint=tr&language_hint=en")
        } else {
            url.append("&language=").append(Uri.encode(language.trim()))
        }
        if (prompt.isNotBlank()) for (k in KEYTERMS) url.append("&keyterm=").append(Uri.encode(k))
        return post(url.toString(), "audio/wav", "Token ${key.trim()}", wav, model, call, ::parseDeepgram)
    }

    private fun post(
        url: String, type: String, auth: String, payload: ByteArray, model: String, call: Call, parse: (String) -> Result
    ): Result {
        var conn: HttpURLConnection? = null
        var ok = false
        try {
            conn = URL(url).openConnection() as HttpURLConnection
            call.conn = conn
            conn.requestMethod = "POST"
            conn.doOutput = true
            conn.connectTimeout = 10_000
            conn.readTimeout = 30_000
            conn.setRequestProperty("Content-Type", type)
            conn.setRequestProperty("Accept", "application/json")
            if (auth.isNotEmpty()) conn.setRequestProperty("Authorization", auth)
            conn.setFixedLengthStreamingMode(payload.size)
            conn.outputStream.use { it.write(payload) }

            val code = conn.responseCode
            GroqLimit.note(conn, code, model)
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val text = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() } ?: ""
            ok = code in 200..299
            return if (ok) parse(text) else Result.Err(describe(code, text), false)
        } catch (e: IOException) {
            return Result.Err(Lang.s(R.string.err_network, e.message ?: e.javaClass.simpleName), true)
        } catch (e: Exception) {
            // Not the message: for a key with a forbidden character it quotes the key.
            return Result.Err(Lang.s(R.string.err_generic, e.javaClass.simpleName), false)
        } finally {
            call.conn = null
            // After a complete answer the closed stream has returned the connection to the pool: the next request to the same
            // server needs no new TLS handshake. disconnect() would close the socket (see Prewarm), so only after a failure.
            if (!ok) try {
                conn?.disconnect()
            } catch (_: Exception) {
            }
        }
    }

    /** Sends 1 s of silence to try the settings; if it returns 200 (with or without text), the key/address/model are correct. */
    fun ping(baseUrl: String, apiKey: String, model: String, language: String): Result =
        transcribe(Wav.silence(1, 16000), baseUrl, apiKey, model, language, "")

    private fun parseOk(text: String): Result = try {
        val o = JSONObject(text)
        val seg = o.optJSONArray("segments")
        var noSpeech = 0.0
        var logProb = 0.0
        for (i in 0 until (seg?.length() ?: 0)) {
            val s = seg?.optJSONObject(i) ?: continue
            noSpeech = maxOf(noSpeech, s.optDouble("no_speech_prob", 0.0))
            logProb = minOf(logProb, s.optDouble("avg_logprob", 0.0))
        }
        Result.Ok(o.optString("text", ""), o.optString("language", ""), noSpeech, logProb)
    } catch (e: Exception) {
        Result.Err(Lang.s(R.string.err_unexpected_response, text.take(120)), false)
    }

    private fun parseDeepgram(text: String): Result = try {
        val best = JSONObject(text).optJSONObject("results")?.optJSONArray("channels")?.optJSONObject(0)
            ?.optJSONArray("alternatives")?.optJSONObject(0)
        // Silence is an answer too: 200 with an empty transcript.
        if (best == null) Result.Err(Lang.s(R.string.err_unexpected_response, text.take(120)), false)
        else Result.Ok(best.optString("transcript", ""), best.optJSONArray("languages")?.join(",")?.replace("\"", "").orEmpty())
    } catch (e: Exception) {
        Result.Err(Lang.s(R.string.err_unexpected_response, text.take(120)), false)
    }

    private fun describe(code: Int, body: String): String {
        val api = try {
            val o = JSONObject(body)
            // Without the account id: it is private, and it pushed the useful part ("try again in ...") out of the message.
            // Deepgram: {"err_code", "err_msg"} or {"category", "message"}.
            o.optJSONObject("error")?.optString("message")?.replace(ACCOUNT, "")
                ?: o.optString("err_msg").ifBlank { o.optString("message") }
        } catch (_: Exception) {
            ""
        }
        val head = when (code) {
            401, 403 -> Lang.s(R.string.http_401, code)
            404 -> Lang.s(R.string.http_404)
            413 -> Lang.s(R.string.http_413)
            429 -> Lang.s(R.string.http_429)
            else -> Lang.s(R.string.http_other, code)
        }
        val tail = api.ifBlank { body.take(120) }
        return if (tail.isBlank()) head else "$head: ${tail.take(160)}"
    }
}
