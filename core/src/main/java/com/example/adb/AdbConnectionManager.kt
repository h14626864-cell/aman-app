package com.example.adb

import android.content.Context
import android.os.Build
import io.github.muntashirakon.adb.AbsAdbConnectionManager
import io.github.muntashirakon.adb.AdbStream
import java.security.PrivateKey
import java.security.cert.Certificate
import java.util.concurrent.TimeUnit

/**
 * Aman's ADB host identity and connection.
 *
 * This is the app speaking the ADB protocol to the phone's own adbd over wireless debugging: the
 * pairing handshake (SPAKE2 + TLS + AES-GCM peer info), the AUTH handshake, and `shell:` streams.
 * All of that lives in libadb-android; this class only supplies the host key and the timeouts.
 *
 * Everything here blocks: call it from Dispatchers.IO.
 */
class AdbConnectionManager(private val context: Context) : AbsAdbConnectionManager() {

    private val keys = AdbKeys(context)

    init {
        setApi(Build.VERSION.SDK_INT)
        setTimeout(20, TimeUnit.SECONDS)
    }

    override fun getPrivateKey(): PrivateKey = keys.privateKey()

    override fun getCertificate(): Certificate = keys.certificate()

    override fun getDeviceName(): String = "aman@android"

    fun keyFingerprint(): String = keys.fingerprint()

    fun hasKey(): Boolean = keys.exists()

    fun forgetKey() = keys.reset()

    /** Pairs with the phone's pairing server. Throws when the code or the port is wrong. */
    fun pairWithCode(host: String, port: Int, code: String): Boolean = pair(host, port, code)

    /** Connects to the wireless-debugging daemon. Throws AdbPairingRequiredException when untrusted. */
    fun connectTo(host: String, port: Int): Boolean = connect(host, port)

    /** Opens a shell stream; the command keeps running while the stream is open. */
    fun openShell(command: String): AdbStream = openStream("shell:$command")

    fun isAlive(): Boolean = isConnected
}
