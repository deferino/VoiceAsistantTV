package com.voiceasistanttv.stt

import android.os.Bundle
import android.util.Log
import java.io.Closeable
import java.io.IOException
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.Inet4Address
import java.net.InetAddress
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket
import java.net.URL
import java.net.URLDecoder
import java.security.SecureRandom
import java.util.concurrent.Executors

/**
 * Service, model and API keys from a phone instead of the remote: a small web page on the home network that exists only while the
 * panel on the TV is open. The code on the TV is needed to see or change anything. The page never shows a stored key.
 * It is plain HTTP (no certificate exists for an address at home), which the TV and the page both say.
 */
class PhoneSetup(private val onEnd: (End) -> Unit) : Closeable {
    enum class End { SAVED, TOO_MANY_CODES }

    private class Request(val path: String, val form: Map<String, String>)

    private val server: ServerSocket
    private val pool = Executors.newFixedThreadPool(4)
    private var wrongCodes = 0

    /** What to type into the phone's browser. */
    val address: String

    val code: String = (100_000 + SecureRandom().nextInt(900_000)).toString()

    /** For the QR code: the address together with the code, so that nothing has to be typed. */
    val link: String get() = "$address/?code=$code"

    init {
        val ip = homeAddress() ?: throw IOException("no home network")
        server = open(ip)
        address = "http://${ip.hostAddress}:${server.localPort}"
    }

    fun start() {
        Thread {
            while (!server.isClosed) {
                val s = try {
                    server.accept()
                } catch (_: IOException) {
                    break
                }
                try {
                    pool.execute { serve(s) }
                } catch (_: java.util.concurrent.RejectedExecutionException) {
                    s.close()
                }
            }
        }.start()
    }

    override fun close() {
        try {
            server.close()
        } catch (_: IOException) {
        }
        pool.shutdown() // an answer that is being sent still goes out
    }

    private fun serve(socket: Socket) {
        var end: End? = null
        try {
            socket.use { s ->
                s.soTimeout = 8000
                val r = read(s.getInputStream()) ?: return
                val html = when {
                    r.path != "/" -> null
                    r.form["code"] == null -> codePage("")
                    !codeOk(r.form["code"].orEmpty()) -> {
                        if (server.isClosed) {
                            end = End.TOO_MANY_CODES
                            donePage(Lang.s(R.string.phone_too_many))
                        } else codePage(Lang.s(R.string.phone_wrong_code))
                    }
                    r.form["save"] == null -> formPage(r.form, "")
                    else -> {
                        val error = save(r.form)
                        if (error == null) {
                            end = End.SAVED
                            donePage(Lang.s(R.string.phone_saved))
                        } else formPage(r.form, error)
                    }
                }
                write(s, html)
            }
        } catch (_: IOException) {
            // The phone closed the connection.
        } catch (e: RuntimeException) {
            Log.w(TAG, "phone page: ${e.javaClass.simpleName}")
        } finally {
            end?.let {
                close()
                onEnd(it)
            }
        }
    }

    @Synchronized
    private fun codeOk(given: String): Boolean {
        if (server.isClosed) return false
        if (given.filter { it.isDigit() } == code) return true
        if (given.isNotBlank() && ++wrongCodes >= MAX_WRONG) close()
        return false
    }

    // ------------------------------------------------------------------ settings

    /** Checks and stores what the phone sent; returns what is wrong, or null. Nothing is stored if something is wrong. */
    @Synchronized
    private fun save(form: Map<String, String>): String? {
        fun field(name: String) = form[name].orEmpty().trim()
        val provider = field("service").substringBefore('|')
        val preset = Config.presets.firstOrNull { it.id == provider } ?: return Lang.s(R.string.phone_pick_service)
        val own = provider == "custom"
        val url = if (own) field("url").trimEnd('/') else preset.baseUrl
        val model = if (own) field("model") else field("service").substringAfter('|').takeIf { it in preset.models } ?: preset.models[0]
        if (own && !Regex("https?://[^\\s/]+.*").matches(url)) return Lang.s(R.string.phone_bad_url)
        if (own && model.isEmpty()) return Lang.s(R.string.phone_no_model)

        val key = field("key")
        if (key.isEmpty() && !own && !hasKey(provider)) return Lang.s(R.string.phone_no_key, name(preset))
        if (key.isNotEmpty() && !own && refused(provider, key)) return Lang.s(R.string.phone_key_refused, name(preset))
        val groq = if (provider == "groq") "" else field("groqKey")
        if (groq.isNotEmpty() && refused("groq", groq)) return Lang.s(R.string.phone_key_refused, "Groq")

        val b = Bundle()
        b.putString("provider", provider)
        b.putString("baseUrl", url)
        b.putString("model", model)
        if (key.isNotEmpty()) b.putString(if (provider == Config.DEEPGRAM) "deepgramKey" else "apiKey", key)
        // Without this, the key of the service used so far would be sent to the own server.
        else if (own && !hasKey(provider)) b.putString("apiKey", "none")
        if (groq.isNotEmpty()) b.putString("groqKey", groq)
        field("refine").takeIf { it in REFINE }?.let { b.putString("refineModel", it) }
        for (k in EXTRAS.keys) field(k).takeIf { it.isNotEmpty() }?.let { b.putString(k, it) }
        Log.i(TAG, "settings from the phone: ${Config.applyExtras(b)} values")
        return null
    }

    /** Is there already a key that belongs to this service? */
    private fun hasKey(provider: String): Boolean = when (provider) {
        "groq" -> Config.refineKey.isNotBlank()
        Config.DEEPGRAM -> Config.deepgramKey.isNotBlank()
        else -> Config.provider == provider && Config.sttKey.isNotBlank()
    }

    /** Asks the service itself. No answer counts as "not refused": the key is stored, "Test the connection" shows the rest. */
    private fun refused(provider: String, key: String): Boolean {
        if (key.any { it <= ' ' || it > '~' }) return true
        val base = Config.preset(provider).baseUrl
        val deepgram = provider == Config.DEEPGRAM
        val url = if (deepgram) "$base/auth/token" else "$base/models"
        return try {
            NetLog.timed(url) {
                val c = URL(url).openConnection() as HttpURLConnection
                try {
                    c.connectTimeout = 6000
                    c.readTimeout = 6000
                    c.setRequestProperty("Authorization", (if (deepgram) "Token " else "Bearer ") + key)
                    c.responseCode.let { it == 401 || it == 403 }
                } finally {
                    c.disconnect()
                }
            }
        } catch (_: IOException) {
            false
        }
    }

    // ------------------------------------------------------------------ pages (no scripts, nothing loaded from elsewhere)

    private fun codePage(error: String) = page(
        error(error) + "<form method=post action=/><label>${esc(Lang.s(R.string.phone_code_label))}" +
                "<input name=code inputmode=numeric autocomplete=off maxlength=7 autofocus></label>" +
                "<button>${esc(Lang.s(R.string.phone_next))}</button></form>"
    )

    private fun formPage(form: Map<String, String>, error: String): String {
        val sent = form["save"] != null
        fun value(name: String, stored: String) = if (sent) form[name].orEmpty() else stored
        val h = StringBuilder(error(error))
        h.append("<form method=post action=/><input type=hidden name=code value=$code><input type=hidden name=save value=1>")
        h.append(label(R.string.phone_service)).append("<select name=service>")
        val now = value("service", "${Config.provider}|${Config.model}")
        val choices = Config.presets.flatMap { p ->
            if (p.id == "custom") listOf("custom|" to p.label) else p.models.map { "${p.id}|$it" to "${name(p)} · $it" }
        }
        val selected = choices.firstOrNull { it.first == now } ?: choices.firstOrNull { it.first.substringBefore('|') == now.substringBefore('|') }
        for ((id, text) in choices) h.append(option(id, text, id == selected?.first))
        h.append("</select></label>")
        h.append(input("key", Lang.s(R.string.phone_key), value("key", ""), Config.sttKey.isNotBlank()))
        h.append("<p class=n>").append(esc(Lang.s(R.string.phone_get_key))).append(" ").append(links()).append("</p>")

        val own = now.startsWith("custom")
        h.append("<details${if (own) " open" else ""}><summary>${esc(Config.preset("custom").label)}</summary>")
        h.append(input("url", Lang.s(R.string.dlg_api_url), value("url", if (own) Config.baseUrl else ""), false))
        h.append(input("model", Lang.s(R.string.dlg_model_name), value("model", if (own) Config.model else ""), false)).append("</details>")

        h.append(label(R.string.row_refine)).append("<select name=refine>")
        val refine = value("refine", Config.refineModel)
        for ((id, text) in REFINE) h.append(option(id, Lang.s(text), id == refine))
        h.append("</select></label>")
        h.append(input("groqKey", Lang.s(R.string.phone_groq_key), value("groqKey", ""), Config.refineKey.isNotBlank()))

        h.append("<details><summary>${esc(Lang.s(R.string.phone_more))}</summary>")
        for ((name, text) in EXTRAS) {
            val city = name == "weatherCity"
            h.append(input(name, Lang.s(text), value(name, if (city) Config.weatherCity else ""), !city && stored(name)))
        }
        h.append("</details><button>${esc(Lang.s(R.string.btn_save))}</button><p class=n>${esc(Lang.s(R.string.phone_plain))}</p></form>")
        return page(h.toString())
    }

    private fun stored(name: String): Boolean = when (name) {
        "tmdbKey" -> Config.tmdbKey
        "youtubeKey" -> Config.youtubeKey
        "spotifyId" -> Config.spotifyId
        "spotifySecret" -> Config.spotifySecret
        "musicLinkKey" -> Config.musicLinkKey
        else -> ""
    }.isNotBlank()

    private fun donePage(text: String) = page("<p class=d>${esc(text)}</p>")

    /** Without the remark in brackets. */
    private fun name(p: Config.Preset) = p.label.substringBefore(" (")

    private fun links() = listOf("Groq" to "console.groq.com/keys", "Deepgram" to "console.deepgram.com", "OpenAI" to "platform.openai.com/api-keys")
        .joinToString(" · ") { (name, url) -> "<a href=https://$url target=_blank rel=noreferrer>$name</a>" }

    private fun label(text: Int) = "<label>${esc(Lang.s(text))}"

    private fun option(value: String, text: String, on: Boolean) = "<option value=\"${esc(value)}\"${if (on) " selected" else ""}>${esc(text)}</option>"

    /** [kept]: there is a stored value, which stays if the field is left empty. */
    private fun input(name: String, text: String, value: String, kept: Boolean) =
        "<label>${esc(text)}<input name=$name value=\"${esc(value)}\" autocomplete=off autocapitalize=none spellcheck=false" +
                (if (kept) " placeholder=\"${esc(Lang.s(R.string.phone_kept))}\"" else "") + "></label>"

    private fun error(text: String) = if (text.isEmpty()) "" else "<p class=e>${esc(text)}</p>"

    private fun page(body: String): String {
        val title = esc(Lang.s(R.string.app_title))
        return "<!doctype html><html lang=${Lang.code()}><meta charset=utf-8><meta name=viewport content=\"width=device-width,initial-scale=1\">" +
                "<title>$title</title><style>$STYLE</style><h1>$title</h1>$body</html>"
    }

    private fun esc(s: String) = s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;").replace("'", "&#39;")

    // ------------------------------------------------------------------ HTTP

    private fun read(input: InputStream): Request? {
        val head = StringBuilder()
        while (!head.endsWith("\r\n\r\n")) {
            val c = input.read()
            if (c < 0 || head.length >= MAX_HEAD) return null
            head.append(c.toChar())
        }
        val lines = head.split("\r\n")
        val first = lines[0].split(' ')
        if (first.size < 2) return null
        val size = lines.firstOrNull { it.startsWith("content-length:", true) }?.substringAfter(':')?.trim()?.toIntOrNull() ?: 0
        if (size !in 0..MAX_BODY) return null
        val body = ByteArray(size)
        java.io.DataInputStream(input).readFully(body)
        fun fields(text: String) = text.split('&').filter { '=' in it }.associate {
            URLDecoder.decode(it.substringBefore('='), "UTF-8") to URLDecoder.decode(it.substringAfter('='), "UTF-8")
        }
        // The address may carry the code (QR code), but nothing that would be saved.
        val form = if (first[0] == "POST") fields(String(body, Charsets.UTF_8)) else fields(first[1].substringAfter('?', "")).filterKeys { it == "code" }
        return Request(first[1].substringBefore('?'), form)
    }

    private fun write(s: Socket, html: String?) {
        val body = (html ?: "").toByteArray()
        val head = "HTTP/1.1 ${if (html == null) "404 Not Found" else "200 OK"}\r\nContent-Type: text/html; charset=utf-8\r\n" +
                "Content-Length: ${body.size}\r\nConnection: close\r\nCache-Control: no-store\r\nReferrer-Policy: no-referrer\r\n" +
                "Content-Security-Policy: default-src 'none'; style-src 'unsafe-inline'; form-action 'self'; frame-ancestors 'none'\r\n\r\n"
        s.getOutputStream().run {
            write(head.toByteArray() + body)
            flush()
        }
    }

    private companion object {
        const val TAG = "VoiceTV"
        const val MAX_WRONG = 5
        const val MAX_HEAD = 8192
        const val MAX_BODY = 16384

        val REFINE = linkedMapOf(
            Config.REFINE_BEST to R.string.refine_best, Config.REFINE_FAST to R.string.refine_fast, Config.REFINE_OFF to R.string.off
        )
        val EXTRAS = linkedMapOf(
            "weatherCity" to R.string.dlg_weather_city, "tmdbKey" to R.string.dlg_tmdb, "youtubeKey" to R.string.dlg_yt_key,
            "spotifyId" to R.string.dlg_spotify_id, "spotifySecret" to R.string.dlg_spotify_secret, "musicLinkKey" to R.string.dlg_musiclink
        )

        const val STYLE = "body{font:17px/1.45 system-ui,sans-serif;background:#0d1217;color:#e8eef0;max-width:34em;margin:0 auto;padding:20px}" +
                "h1{font-size:22px}label{display:block;margin:18px 0 0;color:#a9b5bb}input,select,button{font:inherit;width:100%;box-sizing:border-box;" +
                "margin-top:6px;padding:13px;border-radius:12px;border:1px solid #37444c;background:#1c242b;color:#e8eef0}" +
                "button{margin-top:24px;border:0;background:#6fd3b5;color:#06281f;font-weight:600}details{margin-top:18px}summary{color:#6fd3b5;padding:6px 0}" +
                "a{color:#6fd3b5}.n{color:#87949b;font-size:14px}.e{background:#4a2a1c;color:#ffd9b8;padding:12px;border-radius:12px}.d{font-size:20px}"

        /** Port 8080 is short to type; if another app has it, the next ones. */
        fun open(ip: InetAddress): ServerSocket {
            for (port in listOf(8080, 8090, 8088)) {
                try {
                    return ServerSocket(port, 8, ip)
                } catch (_: IOException) {
                }
            }
            return ServerSocket(0, 8, ip)
        }

        /** The TV's address in the home network (cable or Wi-Fi). */
        fun homeAddress(): InetAddress? = try {
            NetworkInterface.getNetworkInterfaces().toList()
                .filter { it.isUp && !it.isLoopback && !it.isPointToPoint }
                .sortedBy { if (it.name.startsWith("eth")) 0 else if (it.name.startsWith("wlan")) 1 else 2 }
                .flatMap { it.inetAddresses.toList() }
                .firstOrNull { it is Inet4Address && it.isSiteLocalAddress }
        } catch (_: IOException) {
            null
        }
    }
}
