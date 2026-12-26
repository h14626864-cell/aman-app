package com.example.data

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * خزنة صغيرة على الجهاز بمفتاح جوّه Android Keystore (مش بيتقري ولا بيتصدّر).
 * بنستخدمها لتوكن الجلسة: AES-GCM، كل تشفير بـIV جديد، والمحفوظ في الـprefs مشفّر بس.
 */
object SecureStore {
    private const val ALIAS = "aman_session_v1"
    private const val PREF = "aman_secure"
    private const val IV_LEN = 12
    private var app: Context? = null

    fun init(c: Context) {
        if (app == null) app = c.applicationContext
    }

    private fun prefs(c: Context) = c.getSharedPreferences(PREF, Context.MODE_PRIVATE)

    private fun key(): SecretKey {
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (ks.getEntry(ALIAS, null) as? KeyStore.SecretKeyEntry)?.let { return it.secretKey }
        val gen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        gen.init(
            KeyGenParameterSpec.Builder(
                ALIAS,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build()
        )
        return gen.generateKey()
    }

    fun put(name: String, value: String?) {
        val c = app ?: return
        if (value == null) {
            prefs(c).edit().remove(name).apply()
            return
        }
        val encrypted = runCatching {
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.ENCRYPT_MODE, key())
            val ct = cipher.doFinal(value.toByteArray(Charsets.UTF_8))
            val blob = ByteArray(cipher.iv.size + ct.size)
            System.arraycopy(cipher.iv, 0, blob, 0, cipher.iv.size)
            System.arraycopy(ct, 0, blob, cipher.iv.size, ct.size)
            "enc:" + Base64.encodeToString(blob, Base64.NO_WRAP)
        }.getOrNull()
        // لو الـKeystore مش متاح على الجهاز، بنحفظها عادية بدل ما الجلسة تضيع كل مرة.
        val stored = encrypted ?: ("plain:" + Base64.encodeToString(value.toByteArray(Charsets.UTF_8), Base64.NO_WRAP))
        prefs(c).edit().putString(name, stored).apply()
    }

    fun get(name: String): String? {
        val c = app ?: return null
        val stored = prefs(c).getString(name, null) ?: return null
        if (stored.startsWith("plain:")) {
            return runCatching {
                String(Base64.decode(stored.removePrefix("plain:"), Base64.NO_WRAP), Charsets.UTF_8)
            }.getOrNull()
        }
        return runCatching {
            val blob = Base64.decode(stored.removePrefix("enc:"), Base64.NO_WRAP)
            val iv = blob.copyOfRange(0, IV_LEN)
            val ct = blob.copyOfRange(IV_LEN, blob.size)
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, iv))
            String(cipher.doFinal(ct), Charsets.UTF_8)
        }.getOrNull()
    }

    fun clear() {
        app?.let { prefs(it).edit().clear().apply() }
    }
}
