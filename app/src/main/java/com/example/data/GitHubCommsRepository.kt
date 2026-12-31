package com.example.data

import android.content.Context
import android.util.Base64
import com.example.utils.CryptoUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject

class GitHubCommsRepository(private val context: Context) {
    private val client = OkHttpClient()

    var repoOwner: String = ""
    var repoName: String = ""
    var repoBranch: String = "main"
    var githubToken: String = ""

    suspend fun fetchMessagesFromGitHub(channelId: String): List<TacticalMessage> = withContext(Dispatchers.IO) {
        if (repoOwner.isBlank() || repoName.isBlank()) return@withContext emptyList()
        try {
            val apiUrl = "https://api.github.com/repos/$repoOwner/$repoName/contents/channels/$channelId/messages.json?ref=$repoBranch"
            val reqBuilder = Request.Builder().url(apiUrl).addHeader("Accept", "application/vnd.github+json")
            if (githubToken.isNotBlank()) {
                reqBuilder.addHeader("Authorization", "Bearer $githubToken")
            }
            val response = client.newCall(reqBuilder.build()).execute()
            if (response.isSuccessful) {
                val respJson = JSONObject(response.body?.string() ?: "{}")
                val contentBase64 = respJson.optString("content", "")
                if (contentBase64.isNotBlank()) {
                    val decodedBytes = Base64.decode(contentBase64.replace("\n", ""), Base64.DEFAULT)
                    val decodedStr = String(decodedBytes, Charsets.UTF_8)
                    val jsonArray = JSONArray(decodedStr)
                    val list = mutableListOf<TacticalMessage>()
                    for (i in 0 until jsonArray.length()) {
                        val obj = jsonArray.getJSONObject(i)
                        val rawText = obj.optString("text", "")
                        val rawAudio = obj.optString("audioBase64", "")
                        val isEnc = obj.optBoolean("isEncrypted", true)

                        val decryptedText = if (isEnc) CryptoUtils.decrypt(rawText) else rawText
                        val decryptedAudio = if (isEnc) CryptoUtils.decrypt(rawAudio) else rawAudio

                        list.add(
                            TacticalMessage(
                                id = obj.optString("id", "$i"),
                                channelId = channelId,
                                senderId = obj.optString("senderId", "agent"),
                                senderName = obj.optString("senderName", "GITHUB-OPERATIVE"),
                                text = decryptedText,
                                audioBase64 = decryptedAudio,
                                timestamp = obj.optLong("timestamp", System.currentTimeMillis()),
                                type = obj.optString("type", "VOICE"),
                                isEncrypted = isEnc
                            )
                        )
                    }
                    return@withContext list
                }
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
        return@withContext emptyList()
    }

    suspend fun pushMessageToGitHub(channelId: String, newMessage: TacticalMessage): Boolean = withContext(Dispatchers.IO) {
        if (repoOwner.isBlank() || repoName.isBlank() || githubToken.isBlank()) return@withContext false
        try {
            val apiUrl = "https://api.github.com/repos/$repoOwner/$repoName/contents/channels/$channelId/messages.json"
            val getReq = Request.Builder()
                .url(apiUrl)
                .addHeader("Authorization", "Bearer $githubToken")
                .addHeader("Accept", "application/vnd.github+json")
                .build()

            var fileSha: String? = null
            val existingMessages = mutableListOf<JSONObject>()

            val getResp = client.newCall(getReq).execute()
            if (getResp.isSuccessful) {
                val respJson = JSONObject(getResp.body?.string() ?: "{}")
                fileSha = respJson.optString("sha", null)
                val contentBase64 = respJson.optString("content", "")
                if (contentBase64.isNotBlank()) {
                    val decodedBytes = Base64.decode(contentBase64.replace("\n", ""), Base64.DEFAULT)
                    val decodedStr = String(decodedBytes, Charsets.UTF_8)
                    val arr = JSONArray(decodedStr)
                    for (i in 0 until arr.length()) {
                        existingMessages.add(arr.getJSONObject(i))
                    }
                }
            }

            val finalEncryption = newMessage.isEncrypted
            val processedText = if (finalEncryption) CryptoUtils.encrypt(newMessage.text) else newMessage.text
            val processedAudio = if (finalEncryption) CryptoUtils.encrypt(newMessage.audioBase64) else newMessage.audioBase64

            val newObj = JSONObject().apply {
                put("id", "msg_${System.currentTimeMillis()}")
                put("senderId", newMessage.senderId)
                put("senderName", newMessage.senderName)
                put("text", processedText)
                put("audioBase64", processedAudio)
                put("timestamp", newMessage.timestamp)
                put("type", newMessage.type)
                put("isEncrypted", finalEncryption)
            }
            existingMessages.add(newObj)

            val finalArr = JSONArray()
            val startIdx = (existingMessages.size - 40).coerceAtLeast(0)
            for (i in startIdx until existingMessages.size) {
                finalArr.put(existingMessages[i])
            }

            val updatedJsonStr = finalArr.toString(2)
            val encodedContent = Base64.encodeToString(updatedJsonStr.toByteArray(Charsets.UTF_8), Base64.NO_WRAP)

            val putBodyJson = JSONObject().apply {
                put("message", "Tactical Dispatch on channel $channelId via ShadowComm")
                put("content", encodedContent)
                put("branch", repoBranch)
                if (fileSha != null) {
                    put("sha", fileSha)
                }
            }

            val body = putBodyJson.toString().toRequestBody("application/json".toMediaType())
            val putReq = Request.Builder()
                .url(apiUrl)
                .put(body)
                .addHeader("Authorization", "Bearer $githubToken")
                .addHeader("Accept", "application/vnd.github+json")
                .build()

            val putResp = client.newCall(putReq).execute()
            return@withContext putResp.isSuccessful
        } catch (e: Exception) {
            e.printStackTrace()
            return@withContext false
        }
    }
}
