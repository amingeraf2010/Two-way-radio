package com.example.data

import android.content.Context
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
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

    suspend fun sendMessage(channelId: String, text: String, audioBase64: String, type: String = "VOICE") {
        val message = TacticalMessage(
            id = "",
            channelId = channelId,
            senderId = currentUserId,
            senderName = currentUserName,
            text = text,
            audioBase64 = audioBase64,
            timestamp = System.currentTimeMillis(),
            type = type,
            isEncrypted = true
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
            .orderBy("timestamp", Query.Direction.ASCENDING)
            .limit(50)
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    trySend(emptyList())
                    return@addSnapshotListener
                }
                val messages = snapshot?.documents?.mapNotNull { doc ->
                    val msg = doc.toObject(TacticalMessage::class.java)
                    msg?.copy(id = doc.id)
                } ?: emptyList()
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
            PeerDevice("node_1", "SHADOW-RELAY-09", "WIFI", -45, "SECURE"),
            PeerDevice("node_2", "KASHAN-BASE-ALPHA", "WIFI", -58, "ENCRYPTED"),
            PeerDevice("node_3", "TAC-SCANNER-BLE", "BLUETOOTH", -62, "PAIRED"),
            PeerDevice("node_4", "GHOST-NODE-X", "WIFI", -75, "STANDBY"),
            PeerDevice("node_5", "SECURE-COMMS-POD", "BLUETOOTH", -50, "ACTIVE")
        )
    }
}
