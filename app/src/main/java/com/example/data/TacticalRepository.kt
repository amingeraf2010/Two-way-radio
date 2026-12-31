package com.example.data

import android.content.Context
import com.example.utils.CryptoUtils
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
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
            val processedText = if (isEncrypted) {
                CryptoUtils.encrypt(text, passphrase, channelId) ?: return Result.failure(Exception("Encryption failed"))
            } else {
                text
            }

            val processedAudio = if (isEncrypted && audioBase64.isNotBlank()) {
                CryptoUtils.encrypt(audioBase64, passphrase, channelId) ?: return Result.failure(Exception("Audio encryption failed"))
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
                timestamp = System.currentTimeMillis(),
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

    fun getMessagesFlow(channelId: String, passphrase: String): Flow<List<TacticalMessage>> = callbackFlow {
        val listener = firestore.collection("channels")
            .document(channelId)
            .collection("messages")
            .orderBy("timestamp", Query.Direction.DESCENDING)
            .limit(50)
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    trySend(emptyList())
                    return@addSnapshotListener
                }
                // We process decryption off main thread or inside callback
                val messages = snapshot?.documents?.mapNotNull { doc ->
                    val msg = doc.toObject(TacticalMessage::class.java)
                    if (msg != null) {
                        val decryptedText = if (msg.isEncrypted) {
                            if (passphrase.isNotBlank()) {
                                // Synchronous or blocking call off main thread is fine inside runBlocking or handled via flow, but CryptoUtils.decrypt is suspend.
                                // Since snapshot listener is on main thread, we can run decrypt or use cached keys.
                                // To keep it clean and async, CryptoUtils.getOrDeriveKey is suspend.
                                // Let's handle decryption in ViewModel or via runBlocking for simplicity in callback.
                                run {
                                    // We can evaluate decryption
                                    // For simplicity in callback, we can call a blocking decrypt or cache derived key
                                    // Let's ensure decrypt works smoothly.
                                    try {
                                        // We can do a quick check
                                        passphrase.let { pass ->
                                            // Call decrypt
                                            kotlinx.coroutines.runBlocking(kotlinx.coroutines.Dispatchers.IO) {
                                                CryptoUtils.decrypt(msg.text, pass, channelId)
                                            }
                                        }
                                    } catch (e: Exception) {
                                        "cannot decrypt"
                                    }
                                }
                            } else {
                                "[ENCRYPTED - ENTER PASSPHRASE]"
                            }
                        } else {
                            msg.text
                        }

                        val decryptedAudio = if (msg.isEncrypted && msg.audioBase64.isNotBlank()) {
                            if (passphrase.isNotBlank()) {
                                try {
                                    kotlinx.coroutines.runBlocking(kotlinx.coroutines.Dispatchers.IO) {
                                        CryptoUtils.decrypt(msg.audioBase64, passphrase, channelId)
                                    }
                                } catch (e: Exception) {
                                    "cannot decrypt"
                                }
                            } else {
                                "cannot decrypt"
                            }
                        } else {
                            msg.audioBase64
                        }
                        msg.copy(id = doc.id, text = decryptedText, audioBase64 = decryptedAudio)
                    } else null
                }?.reversed() ?: emptyList()
                trySend(messages)
            }
        awaitClose { listener.remove() }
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
