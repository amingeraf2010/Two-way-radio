package com.example.data

data class TacticalChannel(
    val id: String = "ch_01",
    val name: String = "CH-01 ALPHA (SECURE)",
    val frequency: String = "446.000 MHz",
    val band: String = "UHF COMBAT",
    val isEncrypted: Boolean = true,
    val membersCount: Int = 6,
    val description: String = "Primary encrypted tactical comms net."
)

data class TacticalMessage(
    val id: String = "",
    val channelId: String = "ch_01",
    val senderId: String = "",
    val senderName: String = "AGENT-X",
    val text: String = "",
    val audioBase64: String = "",
    val timestamp: Long = System.currentTimeMillis(),
    val type: String = "VOICE", // VOICE, TEXT, ALERT, SOS
    val isEncrypted: Boolean = true
)

data class PeerDevice(
    val id: String,
    val name: String,
    val type: String, // WIFI, BLUETOOTH, RELAY
    val rssi: Int, // dBm
    val status: String // SECURE, UNKNOWN, CONNECTED
)
