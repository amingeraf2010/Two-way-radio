package com.example.utils

import android.util.Base64
import javax.crypto.Cipher
import javax.crypto.spec.SecretKeySpec

object CryptoUtils {
    // 256-bit tactical encryption key (32 bytes)
    private const val ALGORITHM = "AES"
    private val keyValue = "ShadowCommTacticalKey2026Secret!".toByteArray(Charsets.UTF_8)

    fun encrypt(value: String): String {
        if (value.isBlank()) return value
        try {
            val key = SecretKeySpec(keyValue, ALGORITHM)
            val c = Cipher.getInstance(ALGORITHM)
            c.init(Cipher.ENCRYPT_MODE, key)
            val encVal = c.doFinal(value.toByteArray(Charsets.UTF_8))
            return Base64.encodeToString(encVal, Base64.NO_WRAP)
        } catch (e: Exception) {
            e.printStackTrace()
        }
        return value
    }

    fun decrypt(value: String): String {
        if (value.isBlank()) return value
        try {
            val key = SecretKeySpec(keyValue, ALGORITHM)
            val c = Cipher.getInstance(ALGORITHM)
            c.init(Cipher.DECRYPT_MODE, key)
            val decordedValue = Base64.decode(value, Base64.NO_WRAP)
            val decVal = c.doFinal(decordedValue)
            return String(decVal, Charsets.UTF_8)
        } catch (e: Exception) {
            e.printStackTrace()
        }
        return value
    }
}
