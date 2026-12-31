package com.example.data

import android.content.Context
import com.example.utils.CryptoUtils
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import com.google.firebase.firestore.Query
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await

class TacticalRepository(private val context: Context) {
    private val firestore = FirebaseFirestore.getInstance()
    private val auth = FirebaseAuth.getInstance()

    val currentUserId: String
        get() = auth.currentUser?.uid ?: "agent_${System.currentTimeMillis() % 10000}"

    val currentUserName: String
        get() = auth.currentUser?.displayName ?: auth.currentUser?.email?.substringBefore("@") ?: "SHADOW-OPERATIVE"

    suspend fun sendMessage(channelId: String, text: String, audioBase64: String, type: String = "VOICE", isEncrypted: Boolean = true) {
        val finalEncryption = isEncrypted
        val processedText = if (finalEncryption) CryptoUtils.encrypt(text) else text
        val processedAudio = if (finalEncryption) CryptoUtils.encrypt(audioBase64) else audioBase64

        val message = TacticalMessage(
            id = "",
            channelId = channelId,
            senderId = currentUserId,
            senderName = currentUserName,
            text = processedText,
            audioBase64 = processedAudio,
            timestamp = System.currentTimeMillis(),
            type = type,
            isEncrypted = finalEncryption
        )
        try {
            firestore.collection("channels")
                .document(channelId)
                .collection("messages")
                .add(message)
                .await()
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    fun getMessagesFlow(channelId: String): Flow<List<TacticalMessage>> = callbackFlow {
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
                        val decryptedText = if (msg.isEncrypted) CryptoUtils.decrypt(msg.text) else msg.text
                        val decryptedAudio = if (msg.isEncrypted) CryptoUtils.decrypt(msg.audioBase64) else msg.audioBase64
                        msg.copy(id = doc.id, text = decryptedText, audioBase64 = decryptedAudio)
                    } else null
                }?.reversed() ?: emptyList() // Reverse so chronological order is correct
                trySend(messages)
            }
        awaitClose { listener.remove() }
    }

    suspend fun getChannels(): List<TacticalChannel> {
        return listOf(
            TacticalChannel("ch_01", "CH-01 ALPHA (SECURE)", "446.000 MHz", "UHF COMBAT", true, 6, "Primary global tactical comms net."),
            TacticalChannel("ch_02", "CH-02 BRAVO (RECON)", "145.500 MHz", "VHF SECURE", true, 4, "Reconnaissance operative channel."),
            TacticalChannel("ch_03", "CH-03 OMEGA (COVERT)", "27.555 MHz", "HF LONG-RANGE", true, 3, "High-priority intelligence dispatch."),
            TacticalChannel("ch_04", "CH-04 GHOST (QUANTUM)", "1420.0 MHz", "SAT-UPLINK", true, 8, "Quantum encrypted satellite relay."),
            TacticalChannel("ch_05", "CH-05 RAPID (LOCAL)", "433.920 MHz", "ISM BAND", false, 12, "Open local tactical frequency.")
        )
    }

    fun scanNearbyPeers(): List<PeerDevice> {
        return listOf(
            PeerDevice("node_1", "SHADOW-RELAY-${(Math.random() * 90 + 10).toInt()}", "WIFI", (-40..-70).random(), "SECURE"),
            PeerDevice("node_2", "KASHAN-BASE-ALPHA", "WIFI", (-45..-65).random(), "ENCRYPTED"),
            PeerDevice("node_3", "TAC-SCANNER-BLE", "BLUETOOTH", (-50..-80).random(), "PAIRED"),
            PeerDevice("node_4", "GHOST-NODE-X", "WIFI", (-55..-85).random(), "STANDBY"),
            PeerDevice("node_5", "SECURE-COMMS-POD", "BLUETOOTH", (-42..-60).random(), "ACTIVE")
        )
    }
}
