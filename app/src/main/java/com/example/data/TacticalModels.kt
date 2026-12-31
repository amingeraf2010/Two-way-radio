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

data class PeerDevice(
    val id: String,
    val name: String,
    val type: String,
    val rssi: Int,
    val status: String
)
