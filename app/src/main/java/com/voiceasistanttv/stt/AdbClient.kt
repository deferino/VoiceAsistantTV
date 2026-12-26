package com.voiceasistanttv.stt

import android.util.Base64
import java.io.Closeable
import java.io.DataInputStream
import java.io.IOException
import java.math.BigInteger
import java.net.InetSocketAddress
import java.net.Socket
import java.net.SocketTimeoutException
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.security.KeyPair
import java.security.KeyPairGenerator
import java.security.interfaces.RSAPrivateKey
import java.security.interfaces.RSAPublicKey

/**
 * A small adb client, so that the app can run the setup script on the TV it is installed on, the way a computer does (see [SelfSetup]).
 * It speaks the classic protocol of a TV whose debugging listens on a TCP port: sign in with an RSA key that the user allows on
 * the TV once. "Wireless debugging" with a pairing code is a different protocol and is not supported.
 */
class AdbClient(private val port: Int = 5555) : Closeable {
    /** Nothing listens on the port: debugging (over the network) is off. */
    class Off : IOException()

    /** Something else answers, or adb asks for the encrypted protocol with a pairing code. */
    class Unsupported : IOException()

    /** The question on the TV was not answered with "allow". */
    class NotAllowed : IOException()

    private class Message(val command: Int, val arg0: Int, val arg1: Int, val data: ByteArray)

    private val socket = Socket()
    private var maxData = 4096
    private var lastId = 0

    /** Signs in with [key]; [onAsk] is called when the TV asks the user, who then has [waitMs] to answer. */
    fun connect(key: KeyPair, waitMs: Int, onAsk: () -> Unit) {
        try {
            socket.connect(InetSocketAddress("127.0.0.1", port), 2000)
        } catch (_: IOException) {
            throw Off()
        }
        socket.soTimeout = 5000
        socket.tcpNoDelay = true
        send(CNXN, VERSION, MAX_DATA, "host::\u0000".toByteArray())
        var signed = false
        var asked = false
        while (true) {
            val m = try {
                read()
            } catch (e: IOException) {
                throw if (asked) NotAllowed() else if (e is SocketTimeoutException) Unsupported() else e
            }
            when {
                m.command == CNXN -> {
                    maxData = m.arg1.coerceIn(4096, MAX_DATA)
                    return
                }
                m.command == AUTH && m.arg0 == AUTH_TOKEN && !signed -> {
                    // Accepted at once if this key was allowed a moment ago.
                    signed = true
                    send(AUTH, AUTH_SIGNATURE, 0, sign(m.data, key.private as RSAPrivateKey))
                }
                m.command == AUTH && m.arg0 == AUTH_TOKEN && !asked -> {
                    asked = true
                    send(AUTH, AUTH_PUBLIC_KEY, 0, publicKey(key.public as RSAPublicKey))
                    socket.soTimeout = waitMs
                    onAsk()
                }
                m.command == AUTH -> throw NotAllowed()
                else -> throw Unsupported()
            }
        }
    }

    /** Runs [command] (may be a whole script) in the TV's shell and returns what it printed. */
    fun shell(command: String, timeoutMs: Int): String {
        val service = "shell:$command\u0000".toByteArray()
        if (service.size > maxData) throw IOException("command too long: ${service.size} > $maxData")
        socket.soTimeout = timeoutMs
        val id = ++lastId
        send(OPEN, id, 0, service)
        val out = java.io.ByteArrayOutputStream()
        while (true) {
            val m = read()
            if (m.arg1 != id) continue
            when (m.command) {
                WRTE -> {
                    out.write(m.data)
                    send(OKAY, id, m.arg0, ByteArray(0))
                }
                CLSE -> {
                    if (m.arg0 != 0) send(CLSE, id, m.arg0, ByteArray(0))
                    return out.toString("UTF-8")
                }
            }
        }
    }

    override fun close() {
        try {
            socket.close()
        } catch (_: IOException) {
        }
    }

    private fun send(command: Int, arg0: Int, arg1: Int, data: ByteArray) {
        val sum = data.sumOf { it.toInt() and 0xff }
        val b = ByteBuffer.allocate(HEADER + data.size).order(ByteOrder.LITTLE_ENDIAN)
        b.putInt(command).putInt(arg0).putInt(arg1).putInt(data.size).putInt(sum).putInt(command.inv()).put(data)
        socket.getOutputStream().write(b.array())
    }

    private fun read(): Message {
        val input = DataInputStream(socket.getInputStream())
        val h = ByteArray(HEADER)
        input.readFully(h)
        val b = ByteBuffer.wrap(h).order(ByteOrder.LITTLE_ENDIAN)
        val command = b.int
        val arg0 = b.int
        val arg1 = b.int
        val size = b.int
        if (b.getInt(20) != command.inv() || size < 0 || size > MAX_DATA) throw Unsupported()
        return Message(command, arg0, arg1, ByteArray(size).also { input.readFully(it) })
    }

    companion object {
        private const val HEADER = 24
        private const val VERSION = 0x01000000
        private const val MAX_DATA = 256 * 1024
        private const val CNXN = 0x4e584e43
        private const val AUTH = 0x48545541
        private const val OPEN = 0x4e45504f
        private const val OKAY = 0x59414b4f
        private const val WRTE = 0x45545257
        private const val CLSE = 0x45534c43
        private const val AUTH_TOKEN = 1
        private const val AUTH_SIGNATURE = 2
        private const val AUTH_PUBLIC_KEY = 3
        private const val KEY_BITS = 2048
        private const val KEY_BYTES = KEY_BITS / 8

        /** ASN.1 prefix of a SHA-1 digest in a PKCS#1 signature; adb's token takes the place of the digest. */
        private val SHA1_PREFIX = byteArrayOf(0x30, 0x21, 0x30, 0x09, 0x06, 0x05, 0x2b, 0x0e, 0x03, 0x02, 0x1a, 0x05, 0x00, 0x04, 0x14)

        fun newKey(): KeyPair = KeyPairGenerator.getInstance("RSA").apply { initialize(KEY_BITS) }.generateKeyPair()

        private fun sign(token: ByteArray, key: RSAPrivateKey): ByteArray {
            val tail = SHA1_PREFIX + token
            val block = ByteArray(KEY_BYTES) { 0xff.toByte() }
            block[0] = 0
            block[1] = 1
            block[KEY_BYTES - tail.size - 1] = 0
            tail.copyInto(block, KEY_BYTES - tail.size)
            return bytes(BigInteger(1, block).modPow(key.privateExponent, key.modulus))
        }

        /** The key in adb's own format: precomputed values for its RSA code, little endian, then Base64 and a name. */
        private fun publicKey(key: RSAPublicKey): ByteArray {
            val n = key.modulus
            val word = BigInteger.ONE.shiftLeft(32)
            val b = ByteBuffer.allocate(4 + 4 + KEY_BYTES + KEY_BYTES + 4).order(ByteOrder.LITTLE_ENDIAN)
            b.putInt(KEY_BYTES / 4)
            b.putInt(word.subtract(n.mod(word).modInverse(word)).toInt())
            b.put(bytes(n).reversedArray())
            b.put(bytes(BigInteger.ONE.shiftLeft(KEY_BITS * 2).mod(n)).reversedArray())
            b.putInt(key.publicExponent.toInt())
            return (Base64.encodeToString(b.array(), Base64.NO_WRAP) + " voice-search@this-tv\u0000").toByteArray()
        }

        /** Exactly [KEY_BYTES] bytes, big endian. */
        private fun bytes(v: BigInteger): ByteArray {
            val a = v.toByteArray()
            return ByteArray(KEY_BYTES).also { out ->
                val n = minOf(a.size, KEY_BYTES)
                a.copyInto(out, KEY_BYTES - n, a.size - n)
            }
        }
    }
}
