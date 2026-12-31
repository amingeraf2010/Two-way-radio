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
        passphrase: String = ""
    ): Result<Unit> {
        return try {
            ensureSignedIn().getOrThrow()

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
                val messages = snapshot?.documents?.mapNotNull { doc ->
                    val msg = doc.toObject(TacticalMessage::class.java)
                    if (msg != null) {
                        val finalPass = passphrase
                        val decryptedText = if (msg.isEncrypted) {
                            if (finalPass.isNotBlank()) CryptoUtils.decrypt(msg.text, finalPass, channelId) else "[ENCRYPTED - ENTER PASSPHRASE]"
                        } else {
                            msg.text
                        }
                        val decryptedAudio = if (msg.isEncrypted && msg.audioBase64.isNotBlank()) {
                            if (finalPass.isNotBlank()) CryptoUtils.decrypt(msg.audioBase64, finalPass, channelId) else "cannot decrypt"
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
            TacticalChannel("ch_01", "CH-01 ALPHA (SECURE)", "446.000 MHz", "UHF", true, 6, "Primary global tactical comms net."),
            TacticalChannel("ch_02", "CH-02 BRAVO (RECON)", "145.500 MHz", "VHF", true, 4, "Reconnaissance operative channel."),
            TacticalChannel("ch_03", "CH-03 OMEGA (COVERT)", "27.555 MHz", "HF", true, 3, "High-priority intelligence dispatch."),
            TacticalChannel("ch_04", "CH-04 GHOST (QUANTUM)", "1420.0 MHz", "SAT", true, 8, "Quantum encrypted satellite relay."),
            TacticalChannel("ch_05", "CH-05 RAPID (LOCAL)", "433.920 MHz", "ISM", false, 12, "Open local tactical frequency.")
        )
    }

    fun scanNearbyPeers(): List<PeerDevice> {
        return listOf(
            PeerDevice("node_1", "SHADOW-RELAY-${(10..99).random()}", "WIFI", (-70..-40).random(), "SECURE"),
            PeerDevice("node_2", "KASHAN-BASE-ALPHA", "WIFI", (-65..-45).random(), "ENCRYPTED"),
            PeerDevice("node_3", "TAC-SCANNER-BLE", "BLUETOOTH", (-80..-50).random(), "PAIRED"),
            PeerDevice("node_4", "GHOST-NODE-X", "WIFI", (-85..-55).random(), "STANDBY"),
            PeerDevice("node_5", "SECURE-COMMS-POD", "BLUETOOTH", (-60..-42).random(), "ACTIVE")
        )
    }
}
