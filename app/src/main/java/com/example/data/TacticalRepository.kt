package com.example.data

import android.content.Context
import com.example.utils.CryptoUtils
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await

class TacticalRepository(private val context: Context) {
    private val firestore: FirebaseFirestore by lazy {
        try {
            val resId = context.resources.getIdentifier("firestore_database_id", "string", context.packageName)
            val dbId = if (resId != 0) context.getString(resId) else "(default)"
            FirebaseFirestore.getInstance(FirebaseApp.getInstance(), dbId)
        } catch (e: Exception) {
            FirebaseFirestore.getInstance()
        }
    }

    private val auth = FirebaseAuth.getInstance()
    private val prefs = context.getSharedPreferences("shadow_prefs", Context.MODE_PRIVATE)

    val currentUserId: String
        get() = auth.currentUser?.uid ?: "anonymous_agent"

    var currentUserName: String
        get() = prefs.getString("display_name", auth.currentUser?.displayName ?: "OPERATIVE-${(1000..9999).random()}") ?: "OPERATIVE"
        set(value) {
            prefs.edit().putString("display_name", value).apply()
        }

    suspend fun ensureSignedIn(): Result<Unit> {
        return try {
            if (auth.currentUser == null) {
                auth.signInAnonymously().await()
            }
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun cleanupOldMessages(channelId: String) {
        try {
            val sevenDaysAgo = System.currentTimeMillis() - (7L * 24 * 60 * 60 * 1000)
            val snapshot = firestore.collection("channels")
                .document(channelId)
                .collection("messages")
                .whereLessThan("timestamp", sevenDaysAgo)
                .get()
                .await()

            for (doc in snapshot.documents) {
                doc.reference.delete()
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    suspend fun sendMessage(
        channelId: String,
        text: String,
        audioBase64: String,
        type: String = "VOICE",
        passphrase: String = "",
        isChannelEncrypted: Boolean = true
    ): Result<Unit> {
        return try {
            ensureSignedIn().getOrThrow()

            if (isChannelEncrypted && passphrase.isBlank()) {
                return Result.failure(Exception("Cannot send on private channel without a passphrase."))
            }

            val isEncrypted = passphrase.isNotBlank()
            val timestamp = System.currentTimeMillis()
            val aad = messageAad(type, currentUserId, timestamp)
            val processedText = if (isEncrypted) {
                CryptoUtils.encrypt(text, passphrase, channelId, aad) ?: return Result.failure(Exception("Encryption failed"))
            } else {
                text
            }

            val processedAudio = if (isEncrypted && audioBase64.isNotBlank()) {
                CryptoUtils.encrypt(audioBase64, passphrase, channelId, aad) ?: return Result.failure(Exception("Audio encryption failed"))
            } else {
                audioBase64
            }

            val message = TacticalMessage(
                id = "",
                channelId = channelId,
                senderId = currentUserId,
                senderName = currentUserName,
                text = processedText,
                audioBase64 = processedAudio,
                timestamp = timestamp,
                type = type,
                isEncrypted = isEncrypted
            )

            firestore.collection("channels")
                .document(channelId)
                .collection("messages")
                .add(message)
                .await()

            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun getMessagesFlow(channelId: String, passphrase: String): Flow<List<TacticalMessage>> {
        CoroutineScope(Dispatchers.IO).launch {
            cleanupOldMessages(channelId)
        }

        val snapshotFlow: Flow<com.google.firebase.firestore.QuerySnapshot> = callbackFlow {
            val listener = firestore.collection("channels")
                .document(channelId)
                .collection("messages")
                .orderBy("timestamp", Query.Direction.DESCENDING)
                .limit(50)
                .addSnapshotListener { snapshot, error ->
                    if (error != null) {
                        return@addSnapshotListener
                    }
                    if (snapshot != null) {
                        trySend(snapshot)
                    }
                }
            awaitClose { listener.remove() }
        }

        return snapshotFlow.mapLatest { snapshot ->
            snapshot.documents.mapNotNull { doc ->
                val msg = doc.toObject(TacticalMessage::class.java)
                // Every channel is private: unencrypted messages are forged
                if (msg != null && msg.isEncrypted) {
                    val aad = messageAad(msg.type, msg.senderId, msg.timestamp)
                    val decryptedText = if (msg.isEncrypted) {
                        if (passphrase.isNotBlank()) {
                            CryptoUtils.decrypt(msg.text, passphrase, channelId, aad)
                        } else {
                            "[ENCRYPTED - ENTER PASSPHRASE]"
                        }
                    } else {
                        msg.text
                    }

                    val decryptedAudio = if (msg.isEncrypted && msg.audioBase64.isNotBlank()) {
                        if (passphrase.isNotBlank()) {
                            CryptoUtils.decrypt(msg.audioBase64, passphrase, channelId, aad)
                        } else {
                            "cannot decrypt"
                        }
                    } else {
                        msg.audioBase64
                    }
                    msg.copy(id = doc.id, text = decryptedText, audioBase64 = decryptedAudio)
                } else null
            }.reversed()
        }.flowOn(Dispatchers.Default)
    }

    suspend fun getChannels(): List<TacticalChannel> {
        return listOf(
            TacticalChannel("ch_01", "CH-01 ALPHA", "", "SECURE NET", true, 0, "Primary tactical channel."),
            TacticalChannel("ch_02", "CH-02 BRAVO", "", "RECON NET", true, 0, "Reconnaissance channel."),
            TacticalChannel("ch_03", "CH-03 OMEGA", "", "COVERT NET", true, 0, "Covert operations channel.")
        )
    }

    fun scanNearbyPeers(): List<PeerDevice> {
        return listOf(
            PeerDevice("node_1", "RELAY-01", "WIFI", (-70..-40).random(), "SECURE"),
            PeerDevice("node_2", "RELAY-02", "BLUETOOTH", (-65..-45).random(), "ACTIVE")
        )
    }
}
