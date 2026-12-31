package com.example.data

import android.content.Context
import android.util.Base64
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

    // Config stored in SharedPreferences or memory
    var repoOwner: String = ""
    var repoName: String = ""
    var repoBranch: String = "main"
    var githubToken: String = ""

    suspend fun fetchMessagesFromGitHub(channelId: String): List<TacticalMessage> = withContext(Dispatchers.IO) {
        if (repoOwner.isBlank() || repoName.isBlank()) return@withContext emptyList()
        try {
            val url = "https://raw.githubusercontent.com/$repoOwner/$repoName/$repoBranch/channels/$channelId/messages.json"
            val request = Request.Builder().url(url).build()
            val response = client.newCall(request).execute()
            if (response.isSuccessful) {
                val bodyStr = response.body?.string() ?: "[]"
                val jsonArray = JSONArray(bodyStr)
                val list = mutableListOf<TacticalMessage>()
                for (i in 0 until jsonArray.length()) {
                    val obj = jsonArray.getJSONObject(i)
                    list.add(
                        TacticalMessage(
                            id = obj.optString("id", "$i"),
                            channelId = channelId,
                            senderId = obj.optString("senderId", "agent"),
                            senderName = obj.optString("senderName", "GITHUB-OPERATIVE"),
                            text = obj.optString("text", ""),
                            audioBase64 = obj.optString("audioBase64", ""),
                            timestamp = obj.optLong("timestamp", System.currentTimeMillis()),
                            type = obj.optString("type", "VOICE"),
                            isEncrypted = obj.optBoolean("isEncrypted", true)
                        )
                    )
                }
                return@withContext list
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
        return@withContext emptyList()
    }

    suspend fun pushMessageToGitHub(channelId: String, newMessage: TacticalMessage): Boolean = withContext(Dispatchers.IO) {
        if (repoOwner.isBlank() || repoName.isBlank() || githubToken.isBlank()) return@withContext false
        try {
            // 1. Fetch current messages file to get SHA if exists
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

            // Add new message
            val newObj = JSONObject().apply {
                put("id", "msg_${System.currentTimeMillis()}")
                put("senderId", newMessage.senderId)
                put("senderName", newMessage.senderName)
                put("text", newMessage.text)
                put("audioBase64", newMessage.audioBase64)
                put("timestamp", newMessage.timestamp)
                put("type", newMessage.type)
                put("isEncrypted", newMessage.isEncrypted)
            }
            existingMessages.add(newObj)

            // Keep last 30 messages max
            val finalArr = JSONArray()
            val startIdx = (existingMessages.size - 30).coerceAtLeast(0)
            for (i in startIdx until existingMessages.size) {
                finalArr.put(existingMessages[i])
            }

            val updatedJsonStr = finalArr.toString(2)
            val encodedContent = Base64.encodeToString(updatedJsonStr.toByteArray(Charsets.UTF_8), Base64.NO_WRAP)

            // 2. Commit update via PUT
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
