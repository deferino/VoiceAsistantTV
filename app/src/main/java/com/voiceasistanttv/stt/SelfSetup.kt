package com.voiceasistanttv.stt

import android.content.Context
import android.util.Log
import java.io.IOException

/**
 * Sets the app up without a computer: signs in to the adb of the TV it runs on ([AdbClient]) and runs the same script as install.bat
 * (`scripts/tv-setup.sh`, packed into the app by the build). The key for the sign-in is made for one run and is never stored.
 */
object SelfSetup {
    enum class Result { OK, NOT_BOUND, DEBUGGING_OFF, UNSUPPORTED, NOT_ALLOWED, FAILED }

    private const val TAG = "VoiceTV"
    private const val SCRIPT = "tv-setup.sh"
    private const val ANSWER_MS = 90_000
    private const val SCRIPT_MS = 40_000

    /** The script prints this once the system has connected to the assistant service. */
    private const val BOUND = "STATUS: assistant service connected"

    @Volatile
    private var waiting: AdbClient? = null

    /** Blocking. [onAsk]: the TV shows its question now; [onAllowed]: it was answered and the script runs. */
    fun run(ctx: Context, onAsk: () -> Unit, onAllowed: () -> Unit): Result {
        val adb = AdbClient()
        val result = try {
            // If the app loses the connection halfway, the script still has to finish: it takes the assistant setting out for a moment.
            val script = "trap '' HUP\n" + ctx.assets.open(SCRIPT).use { it.readBytes().toString(Charsets.UTF_8) }
            adb.connect(AdbClient.newKey(), ANSWER_MS) {
                waiting = adb
                onAsk()
            }
            waiting = null
            onAllowed()
            if (adb.shell(script, SCRIPT_MS).contains(BOUND)) Result.OK else Result.NOT_BOUND
        } catch (_: AdbClient.Off) {
            Result.DEBUGGING_OFF
        } catch (_: AdbClient.Unsupported) {
            Result.UNSUPPORTED
        } catch (_: AdbClient.NotAllowed) {
            Result.NOT_ALLOWED
        } catch (e: IOException) {
            Log.w(TAG, "setup on the TV: ${e.javaClass.simpleName}")
            Result.FAILED
        } finally {
            waiting = null
            adb.close()
        }
        Log.i(TAG, "setup on the TV: $result")
        return result
    }

    /** The question on the TV was closed without "allow" (adb itself does not report that): stop waiting for it. */
    fun giveUp() {
        waiting?.close()
    }
}
