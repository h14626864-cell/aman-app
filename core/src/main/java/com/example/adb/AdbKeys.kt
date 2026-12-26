package com.example.adb

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Log
import java.math.BigInteger
import java.security.KeyPairGenerator
import java.security.KeyStore
import java.security.MessageDigest
import java.security.PrivateKey
import java.security.cert.Certificate
import java.security.cert.X509Certificate
import java.util.Calendar
import javax.security.auth.x500.X500Principal

/**
 * The app's own ADB host key.
 *
 * Android's ADB daemon identifies a host by the RSA key it signs with, so Aman needs a key pair of
 * its own, plus a self-signed certificate wrapping the public half (that certificate is what the
 * TLS layer presents during wireless-debugging pairing and connect).
 *
 * The key lives in the Android keystore: it never leaves the device and cannot be exported. It is
 * created with RSA-PSS enabled because TLS 1.3 requires PSS signatures on the CertificateVerify
 * message.
 */
class AdbKeys(private val context: Context) {

    companion object {
        private const val TAG = "AdbKeys"
        const val ALIAS = "aman_adb_host_key_v2"
    }

    @Volatile private var cachedKey: PrivateKey? = null
    @Volatile private var cachedCert: Certificate? = null

    fun privateKey(): PrivateKey = ensureKeyMaterial().first

    fun certificate(): Certificate = ensureKeyMaterial().second

    /** SHA-256 of the certificate's public key, shown in Settings so it can be matched on the phone. */
    fun fingerprint(): String {
        return try {
            val cert = certificate() as X509Certificate
            val digest = MessageDigest.getInstance("SHA-256").digest(cert.publicKey.encoded)
            digest.joinToString(":") { String.format("%02X", it) }.take(23)
        } catch (t: Throwable) {
            "unavailable"
        }
    }

    /** True when a key already exists (i.e. this phone has been given Aman's key at least once). */
    fun exists(): Boolean = try {
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        ks.containsAlias(ALIAS)
    } catch (t: Throwable) {
        false
    }

    /** Deletes the host key. The next pairing starts from a clean identity. */
    fun reset() {
        try {
            val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
            if (ks.containsAlias(ALIAS)) ks.deleteEntry(ALIAS)
        } catch (t: Throwable) {
            Log.w(TAG, "Could not delete ADB key: ${t.javaClass.simpleName}")
        }
        cachedKey = null
        cachedCert = null
    }

    @Synchronized
    private fun ensureKeyMaterial(): Pair<PrivateKey, Certificate> {
        cachedKey?.let { key -> cachedCert?.let { cert -> return key to cert } }
        val keyStore = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        // Remove the key left behind by the previous version.
        runCatching { keyStore.deleteEntry("aman_adb_host_key") }
        if (!keyStore.containsAlias(ALIAS)) {
            val generator = KeyPairGenerator.getInstance(KeyProperties.KEY_ALGORITHM_RSA, "AndroidKeyStore")
            val notBefore = Calendar.getInstance().time
            val notAfter = Calendar.getInstance().apply { add(Calendar.YEAR, 20) }.time
            val spec = KeyGenParameterSpec.Builder(
                ALIAS,
                KeyProperties.PURPOSE_SIGN or KeyProperties.PURPOSE_VERIFY or
                    KeyProperties.PURPOSE_DECRYPT
            )
                .setKeySize(2048)
                // TLS signs through a raw RSA operation on keystore keys.
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setRandomizedEncryptionRequired(false)
                .setDigests(
                    KeyProperties.DIGEST_NONE,
                    KeyProperties.DIGEST_SHA256,
                    KeyProperties.DIGEST_SHA384,
                    KeyProperties.DIGEST_SHA512
                )
                .setSignaturePaddings(
                    KeyProperties.SIGNATURE_PADDING_RSA_PSS,
                    KeyProperties.SIGNATURE_PADDING_RSA_PKCS1
                )
                // Same subject adb itself uses, so the phone shows a recognisable key.
                .setCertificateSubject(X500Principal("CN=Android Debug,O=Android,C=US"))
                .setCertificateSerialNumber(BigInteger.valueOf(System.currentTimeMillis()))
                .setCertificateNotBefore(notBefore)
                .setCertificateNotAfter(notAfter)
                .build()
            generator.initialize(spec)
            generator.generateKeyPair()
            Log.i(TAG, "Generated ADB host key")
        }
        val key = keyStore.getKey(ALIAS, null) as PrivateKey
        val cert = keyStore.getCertificate(ALIAS)
            ?: throw IllegalStateException("ADB key exists without a certificate")
        cachedKey = key
        cachedCert = cert
        return key to cert
    }
}
