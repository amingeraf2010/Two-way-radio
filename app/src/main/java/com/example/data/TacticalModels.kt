package com.example.data

data class TacticalChannel(
    val id: String = "ch_01",
    val name: String = "CH-01 ALPHA",
    val frequency: String = "",
    val band: String = "SECURE NET",
    val isEncrypted: Boolean = true,
    val membersCount: Int = 0,
    val description: String = "Tactical comms channel."
)

data class TacticalMessage(
    val id: String = "",
    val channelId: String = "ch_01",
    val senderId: String = "",
    val senderName: String = "OPERATIVE",
    val text: String = "",
    val audioBase64: String = "",
    val timestamp: Long = System.currentTimeMillis(),
    val type: String = "VOICE", // VOICE, TEXT, SOS
    val isEncrypted: Boolean = true
)

/** Header fields bound to the ciphertext, so they cannot be changed or reused by someone else. */
fun messageAad(type: String, senderId: String, timestamp: Long) = "$type|$senderId|$timestamp"

data class PeerDevice(
    val id: String,
    val name: String,
    val type: String,
    val rssi: Int,
    val status: String
)
