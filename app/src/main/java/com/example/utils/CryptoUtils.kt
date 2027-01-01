package com.example.utils

import android.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.security.SecureRandom
import java.util.concurrent.ConcurrentHashMap
import javax.crypto.Cipher
import javax.crypto.SecretKey
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

object CryptoUtils {
    private const val ITERATIONS = 310000
    private const val KEY_LENGTH = 256
    private const val GCM_TAG_LENGTH = 128
    private const val IV_LENGTH = 12

    // Thread-safe key cache
    private val keyCache = ConcurrentHashMap<String, SecretKey>()

    suspend fun getOrDeriveKey(passphrase: String, channelId: String): SecretKey = withContext(Dispatchers.Default) {
        val cacheKey = "$channelId:$passphrase"
        keyCache[cacheKey]?.let { return@withContext it }

        val salt = channelId.toByteArray(Charsets.UTF_8)
        val factory = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
        val spec = PBEKeySpec(passphrase.toCharArray(), salt, ITERATIONS, KEY_LENGTH)
        val tmp = factory.generateSecret(spec)
        val key = SecretKeySpec(tmp.encoded, "AES")
        keyCache[cacheKey] = key
        return@withContext key
    }

    suspend fun encrypt(plainText: String, passphrase: String, channelId: String, aad: String): String? = withContext(Dispatchers.Default) {
        if (plainText.isBlank()) return@withContext plainText
        try {
            val secretKey = getOrDeriveKey(passphrase, channelId)
            
            val iv = ByteArray(IV_LENGTH)
            SecureRandom().nextBytes(iv)

            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            val parameterSpec = GCMParameterSpec(GCM_TAG_LENGTH, iv)
            cipher.init(Cipher.ENCRYPT_MODE, secretKey, parameterSpec)
            cipher.updateAAD(aad.toByteArray(Charsets.UTF_8))

            val encryptedBytes = cipher.doFinal(plainText.toByteArray(Charsets.UTF_8))
            
            val combined = ByteArray(iv.size + encryptedBytes.size)
            System.arraycopy(iv, 0, combined, 0, iv.size)
            System.arraycopy(encryptedBytes, 0, combined, iv.size, encryptedBytes.size)

            return@withContext Base64.encodeToString(combined, Base64.NO_WRAP)
        } catch (e: Exception) {
            e.printStackTrace()
            return@withContext null
        }
    }

    suspend fun decrypt(cipherText: String, passphrase: String, channelId: String, aad: String): String = withContext(Dispatchers.Default) {
        if (cipherText.isBlank()) return@withContext cipherText
        try {
            val combined = Base64.decode(cipherText, Base64.NO_WRAP)
            if (combined.size <= IV_LENGTH) return@withContext "cannot decrypt"

            val secretKey = getOrDeriveKey(passphrase, channelId)

            val iv = ByteArray(IV_LENGTH)
            System.arraycopy(combined, 0, iv, 0, IV_LENGTH)

            val encryptedBytes = ByteArray(combined.size - IV_LENGTH)
            System.arraycopy(combined, IV_LENGTH, encryptedBytes, 0, encryptedBytes.size)

            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            val parameterSpec = GCMParameterSpec(GCM_TAG_LENGTH, iv)
            cipher.init(Cipher.DECRYPT_MODE, secretKey, parameterSpec)
            cipher.updateAAD(aad.toByteArray(Charsets.UTF_8))

            val decryptedBytes = cipher.doFinal(encryptedBytes)
            return@withContext String(decryptedBytes, Charsets.UTF_8)
        } catch (e: Exception) {
            e.printStackTrace()
            return@withContext "cannot decrypt"
        }
    }
}
