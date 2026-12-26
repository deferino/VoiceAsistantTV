package com.voiceasistanttv.stt

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInfo
import android.content.pm.PackageInstaller
import android.content.pm.PackageManager
import android.os.Build
import android.util.Log
import android.widget.Toast
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

/**
 * Updates from the project's GitHub releases, only when the user asks for it. The new APK is installed over the app by Android itself,
 * which accepts it only with the same signature; settings, permissions and the assistant key stay, so no adb is needed.
 */
object Updater {
    private const val REPO = "deferino/VoiceAsistantTV"
    private const val URL_LATEST = "https://api.github.com/repos/$REPO/releases/latest"
    private const val DOWNLOADS = "https://github.com/$REPO/releases/download/"
    private const val MAX_BYTES = 50L * 1024 * 1024
    private const val TAG = "VoiceTV"

    class Release(val version: String, val notes: String, val apkUrl: String?, val sha256: String?)

    enum class Check { OK, BROKEN, OTHER_SIGNATURE, NOT_NEWER }

    /** Shows Android's question on top of the settings screen; without it (the screen is gone) it opens on its own. */
    @Volatile
    var onQuestion: ((Intent) -> Unit)? = null

    /** Called on the main thread if Android did not install the update; null = the user cancelled. */
    @Volatile
    var onFailed: ((String?) -> Unit)? = null

    fun installed(ctx: Context): String = ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionName ?: ""

    /** The newest published release. Blocking. */
    fun latest(): Release {
        val o = JSONObject(open(URL_LATEST).use { c -> c.inputStream.use { it.readBytes().toString(Charsets.UTF_8) } })
        val assets = o.optJSONArray("assets")
        val apk = (0 until (assets?.length() ?: 0)).mapNotNull { assets?.optJSONObject(it) }.firstOrNull {
            it.optString("name").endsWith(".apk") && it.optString("browser_download_url").startsWith(DOWNLOADS)
        }
        return Release(
            o.getString("tag_name").removePrefix("v"), o.optString("body"), apk?.optString("browser_download_url"),
            apk?.optString("digest")?.takeIf { it.startsWith("sha256:") }?.removePrefix("sha256:")
        )
    }

    /** "0.10.0" is newer than "0.9.1". */
    fun isNewer(version: String, than: String): Boolean {
        fun parts(v: String) = v.substringBefore('-').split('.').map { p -> p.filter { it.isDigit() }.toIntOrNull() ?: 0 }
        val a = parts(version)
        val b = parts(than)
        for (i in 0 until maxOf(a.size, b.size)) {
            val d = a.getOrElse(i) { 0 } - b.getOrElse(i) { 0 }
            if (d != 0) return d > 0
        }
        return false
    }

    /** Blocking; [onPercent] is called on the calling thread. */
    fun download(ctx: Context, release: Release, onPercent: (Int) -> Unit): File {
        val url = release.apkUrl ?: throw IOException("no APK")
        val file = File(ctx.cacheDir, "update.apk")
        val sha = MessageDigest.getInstance("SHA-256")
        open(url).use { c ->
            val total = c.http.contentLength
            var done = 0L
            var shown = -1
            try {
                c.inputStream.use { input ->
                    file.outputStream().use { out ->
                        val buf = ByteArray(32 * 1024)
                        while (true) {
                            val n = input.read(buf)
                            if (n < 0) break
                            done += n
                            if (done > MAX_BYTES) throw IOException("too large")
                            out.write(buf, 0, n)
                            sha.update(buf, 0, n)
                            val percent = if (total > 0) (done * 100 / total).toInt() else 0
                            if (percent != shown) {
                                shown = percent
                                onPercent(percent)
                            }
                        }
                    }
                }
            } catch (e: IOException) {
                Log.w(TAG, "update download stopped after $done of $total bytes")
                file.delete()
                throw IOException(Lang.s(R.string.update_cut))
            }
        }
        val got = sha.digest().joinToString("") { "%02x".format(it) }
        if (release.sha256 != null && !got.equals(release.sha256, true)) {
            file.delete()
            throw IOException(Lang.s(R.string.update_broken))
        }
        return file
    }

    /** What Android would refuse anyway, found before it asks the user. */
    @Suppress("DEPRECATION")
    fun check(ctx: Context, file: File): Check {
        val pm = ctx.packageManager
        val new = pm.getPackageArchiveInfo(file.path, PackageManager.GET_SIGNATURES) ?: return Check.BROKEN
        val now = pm.getPackageInfo(ctx.packageName, PackageManager.GET_SIGNATURES)
        fun signers(p: PackageInfo) = p.signatures?.map { it.toCharsString() }?.toSet().orEmpty()
        return when {
            new.packageName != ctx.packageName -> Check.BROKEN
            signers(new) != signers(now) -> Check.OTHER_SIGNATURE
            new.versionCode <= now.versionCode -> Check.NOT_NEWER
            else -> Check.OK
        }
    }

    /** May this app ask Android to install something? Below Android 8 there is one switch for all apps, which Android asks about itself. */
    fun mayInstall(ctx: Context): Boolean = Build.VERSION.SDK_INT < 26 || ctx.packageManager.canRequestPackageInstalls()

    /** Hands the file to Android, which asks the user and then replaces the app (this process ends). Blocking. */
    fun install(ctx: Context, file: File) {
        val installer = ctx.packageManager.packageInstaller
        for (old in installer.mySessions) installer.abandonSession(old.sessionId)
        val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL)
        params.setAppPackageName(ctx.packageName)
        params.setSize(file.length())
        val id = installer.createSession(params)
        installer.openSession(id).use { s ->
            s.openWrite("app", 0, file.length()).use { out ->
                file.inputStream().use { it.copyTo(out) }
                s.fsync(out)
            }
            // Android adds the result to this intent, so it has to be changeable.
            val flags = PendingIntent.FLAG_UPDATE_CURRENT or if (Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_MUTABLE else 0
            s.commit(PendingIntent.getBroadcast(ctx, id, Intent(ctx, UpdateReceiver::class.java), flags).intentSender)
        }
        file.delete()
    }

    private class Connection(val http: HttpURLConnection) : java.io.Closeable {
        val inputStream get() = http.inputStream
        override fun close() = http.disconnect()
    }

    private fun open(url: String): Connection {
        val c = URL(url).openConnection() as HttpURLConnection
        c.connectTimeout = 10_000
        c.readTimeout = 20_000
        c.setRequestProperty("User-Agent", "VoiceSearch") // GitHub answers only requests with one
        try {
            val code = NetLog.timed(url) { c.responseCode }
            if (code != 200) throw IOException("HTTP $code")
        } catch (e: IOException) {
            c.disconnect()
            throw e
        }
        return Connection(c)
    }

    fun failed(status: Int, message: String?) {
        Log.w(TAG, "update not installed: $status")
        val text = if (status == PackageInstaller.STATUS_FAILURE_ABORTED) null else message ?: "$status"
        onFailed?.invoke(text)
    }
}

/** What Android says about the installation ([Updater.install]), and a short notice once the new version is in place. */
class UpdateReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == Intent.ACTION_MY_PACKAGE_REPLACED) {
            Toast.makeText(context, Lang.s(R.string.update_done, Updater.installed(context)), Toast.LENGTH_LONG).show()
            return
        }
        val status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)
        when (status) {
            PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                @Suppress("DEPRECATION")
                val question = intent.getParcelableExtra<Intent>(Intent.EXTRA_INTENT) ?: return
                Updater.onQuestion?.invoke(question) ?: context.startActivity(question.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }
            PackageInstaller.STATUS_SUCCESS -> {}
            else -> Updater.failed(status, intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE))
        }
    }
}
