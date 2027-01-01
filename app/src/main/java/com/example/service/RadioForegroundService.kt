package com.example.service

import android.app.*
import android.content.Intent
import android.os.IBinder
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import com.example.audio.AudioHandler
import com.example.audio.RadioSoundPlayer
import com.example.data.TacticalMessage
import com.example.utils.CryptoUtils
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import kotlinx.coroutines.*
import kotlinx.coroutines.tasks.await

class RadioForegroundService : Service() {
    private val serviceScope = CoroutineScope(Dispatchers.IO + SupervisorJob())
    private var wakeLock: PowerManager.WakeLock? = null
    private val audioHandler by lazy { AudioHandler(this) }

    private var activeChannelId = "ch_01"
    private var channelPassphrase = ""
    private var firestoreListener: com.google.firebase.firestore.ListenerRegistration? = null
    private val seenMessageIds = mutableSetOf<String>()
    private var isFirstSnapshot = true

    companion object {
        const val ACTION_START = "ACTION_START_RADIO_SERVICE"
        const val ACTION_STOP = "ACTION_STOP_RADIO_SERVICE"
        const val EXTRA_CHANNEL_ID = "EXTRA_CHANNEL_ID"
        const val EXTRA_PASSPHRASE = "EXTRA_PASSPHRASE"
        const val NOTIF_ID = 1001
        const val MSG_NOTIF_ID = 1002
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        val powerManager = getSystemService(POWER_SERVICE) as PowerManager
        wakeLock = powerManager.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "ShadowComm::RadioWakeLock").apply {
            acquire(10 * 60 * 60 * 1000L) // 10 hours max
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                stopForeground(true)
                stopSelf()
                return START_NOT_STICKY
            }
            ACTION_START -> {
                val newChannel = intent.getStringExtra(EXTRA_CHANNEL_ID) ?: "ch_01"
                val newPass = intent.getStringExtra(EXTRA_PASSPHRASE) ?: ""

                if (newChannel != activeChannelId || newPass != channelPassphrase) {
                    activeChannelId = newChannel
                    channelPassphrase = newPass
                    restartListener()
                }
            }
        }

        startForeground(NOTIF_ID, createPersistentNotification())
        return START_STICKY
    }

    private fun createPersistentNotification(): Notification {
        val channelId = "radio_service_channel"
        val manager = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
        val channel = NotificationChannel(channelId, "Radio Background Service", NotificationManager.IMPORTANCE_LOW)
        manager.createNotificationChannel(channel)

        val stopIntent = Intent(this, RadioForegroundService::class.java).apply { action = ACTION_STOP }
        val stopPendingIntent = PendingIntent.getService(this, 0, stopIntent, PendingIntent.FLAG_IMMUTABLE)

        return NotificationCompat.Builder(this, channelId)
            .setContentTitle("Radio is on")
            .setContentText("Listening on tactical channel: $activeChannelId")
            .setSmallIcon(android.R.drawable.stat_sys_headset)
            .addAction(android.R.drawable.ic_menu_close_clear_cancel, "Turn off", stopPendingIntent)
            .setOngoing(true)
            .build()
    }

    private fun restartListener() {
        firestoreListener?.remove()
        seenMessageIds.clear()
        isFirstSnapshot = true

        val firestore = try {
            val resId = resources.getIdentifier("firestore_database_id", "string", packageName)
            val dbId = if (resId != 0) getString(resId) else "(default)"
            FirebaseFirestore.getInstance(FirebaseApp.getInstance(), dbId)
        } catch (e: Exception) {
            FirebaseFirestore.getInstance()
        }

        val auth = FirebaseAuth.getInstance()
        if (auth.currentUser == null) return

        firestoreListener = firestore.collection("channels")
            .document(activeChannelId)
            .collection("messages")
            .orderBy("timestamp", Query.Direction.DESCENDING)
            .limit(30)
            .addSnapshotListener { snapshot, error ->
                if (error != null) return@addSnapshotListener
                serviceScope.launch {
                    val docs = snapshot?.documents ?: return@launch
                    for (doc in docs) {
                        val msg = doc.toObject(TacticalMessage::class.java)
                        if (msg != null) {
                            if (isFirstSnapshot) {
                                seenMessageIds.add(doc.id)
                            } else if (!seenMessageIds.contains(doc.id)) {
                                seenMessageIds.add(doc.id)
                                // New message arrived in background!
                                handleIncomingMessage(msg)
                            }
                        }
                    }
                    isFirstSnapshot = false
                }
            }
    }

    private suspend fun handleIncomingMessage(msg: TacticalMessage) {
        val currentUid = FirebaseAuth.getInstance().currentUser?.uid ?: ""
        if (msg.senderId == currentUid) return

        // Decrypt text if encrypted
        val decryptedText = if (msg.isEncrypted && channelPassphrase.isNotBlank()) {
            CryptoUtils.decrypt(msg.text, channelPassphrase, activeChannelId)
        } else {
            msg.text
        }

        val decryptedAudio = if (msg.isEncrypted && msg.audioBase64.isNotBlank() && channelPassphrase.isNotBlank()) {
            CryptoUtils.decrypt(msg.audioBase64, channelPassphrase, activeChannelId)
        } else {
            msg.audioBase64
        }

        // Show notification showing ONLY sender name, not content
        showSenderNotification(msg.senderName, msg.type)

        // Play incoming sound and voice
        when (msg.type) {
            "SOS" -> {
                RadioSoundPlayer.playSosAlarm()
            }
            "CALL" -> {
                RadioSoundPlayer.playCallRing()
            }
            "TEXT" -> {
                RadioSoundPlayer.playIncomingText()
            }
            else -> {
                RadioSoundPlayer.playIncomingVoice()
                if (decryptedAudio.isNotBlank() && decryptedAudio != "cannot decrypt") {
                    audioHandler.playAudio(decryptedAudio)
                }
            }
        }
    }

    private fun showSenderNotification(senderName: String, type: String) {
        val channelId = "radio_messages_channel"
        val manager = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
        val channel = NotificationChannel(channelId, "Incoming Radio Transmissions", NotificationManager.IMPORTANCE_HIGH)
        manager.createNotificationChannel(channel)

        val title = when (type) {
            "SOS" -> "SOS Alarm from $senderName"
            "CALL" -> "Incoming Call from $senderName"
            else -> "Incoming Transmission from $senderName"
        }

        val notification = NotificationCompat.Builder(this, channelId)
            .setContentTitle(title)
            .setContentText("New secure signal received")
            .setSmallIcon(android.R.drawable.stat_notify_chat)
            .setAutoCancel(true)
            .build()

        manager.notify(MSG_NOTIF_ID, notification)
    }

    override fun onDestroy() {
        firestoreListener?.remove()
        serviceScope.cancel()
        wakeLock?.release()
        super.onDestroy()
    }
}
