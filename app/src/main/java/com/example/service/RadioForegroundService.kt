package com.example.service

import android.app.*
import android.content.Context
import android.content.Intent
import android.os.IBinder
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import com.example.audio.AudioHandler
import com.example.audio.RadioSoundPlayer
import com.example.audio.TacticalSoundEngine
import com.example.data.TacticalMessage
import com.example.utils.CryptoUtils
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import kotlinx.coroutines.*
import kotlinx.coroutines.channels.Channel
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

    // Single sequential queue for incoming sounds and voice playback so they never overlap
    private sealed class PlaybackTask {
        data class PlaySound(val type: String) : PlaybackTask()
        data class PlayVoice(val audioBase64: String) : PlaybackTask()
    }
    private val playbackQueue = Channel<PlaybackTask>(Channel.UNLIMITED)
    private var playbackJob: Job? = null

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
            acquire(10 * 60 * 60 * 1000L)
        }
        startPlaybackConsumer()
    }

    private fun startPlaybackConsumer() {
        playbackJob?.cancel()
        playbackJob = serviceScope.launch(Dispatchers.IO) {
            for (task in playbackQueue) {
                when (task) {
                    is PlaybackTask.PlaySound -> {
                        when (task.type) {
                            "SOS" -> RadioSoundPlayer.playSosAlarm()
                            "CALL" -> RadioSoundPlayer.playCallRing()
                            "TEXT" -> RadioSoundPlayer.playIncomingText()
                            else -> RadioSoundPlayer.playIncomingVoice()
                        }
                    }
                    is PlaybackTask.PlayVoice -> {
                        if (task.audioBase64.isNotBlank() && task.audioBase64 != "cannot decrypt") {
                            audioHandler.playAudio(task.audioBase64)
                        }
                    }
                }
            }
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
                val newChannel = intent.getStringExtra(EXTRA_CHANNEL_ID) ?: activeChannelId
                val newPass = intent.getStringExtra(EXTRA_PASSPHRASE) ?: channelPassphrase

                // Save passphrase securely in encrypted or private prefs for service restart restoration
                saveRestoredState(newChannel, newPass)

                if (newChannel != activeChannelId || newPass != channelPassphrase || firestoreListener == null) {
                    activeChannelId = newChannel
                    channelPassphrase = newPass
                    restartListener()
                }
            }
            else -> {
                // Restore state after service restart
                val restored = loadRestoredState()
                activeChannelId = restored.first
                channelPassphrase = restored.second
                restartListener()
            }
        }

        startForeground(NOTIF_ID, createPersistentNotification())
        return START_STICKY
    }

    private fun saveRestoredState(channelId: String, passphrase: String) {
        val prefs = getSharedPreferences("radio_service_prefs", Context.MODE_PRIVATE)
        prefs.edit()
            .putString("restored_channel", channelId)
            .putString("restored_pass", passphrase)
            .apply()
    }

    private fun loadRestoredState(): Pair<String, String> {
        val prefs = getSharedPreferences("radio_service_prefs", Context.MODE_PRIVATE)
        return Pair(
            prefs.getString("restored_channel", "ch_01") ?: "ch_01",
            prefs.getString("restored_pass", "") ?: ""
        )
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

        serviceScope.launch {
            val auth = FirebaseAuth.getInstance()
            try {
                if (auth.currentUser == null) {
                    auth.signInAnonymously().await()
                }
            } catch (e: Exception) {
                e.printStackTrace()
                return@launch
            }

            val firestore = try {
                val resId = resources.getIdentifier("firestore_database_id", "string", packageName)
                val dbId = if (resId != 0) getString(resId) else "(default)"
                FirebaseFirestore.getInstance(FirebaseApp.getInstance(), dbId)
            } catch (e: Exception) {
                FirebaseFirestore.getInstance()
            }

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
                                    handleIncomingMessage(msg)
                                }
                            }
                        }
                        isFirstSnapshot = false
                    }
                }
        }
    }

    private suspend fun handleIncomingMessage(msg: TacticalMessage) {
        val currentUid = FirebaseAuth.getInstance().currentUser?.uid ?: ""
        if (msg.senderId == currentUid) return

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

        // Enqueue sound and voice playback into sequential queue
        playbackQueue.send(PlaybackTask.PlaySound(msg.type))
        if (msg.type != "SOS" && msg.type != "CALL" && msg.type != "TEXT") {
            playbackQueue.send(PlaybackTask.PlayVoice(decryptedAudio))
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
        playbackJob?.cancel()
        serviceScope.cancel()
        wakeLock?.release()
        super.onDestroy()
    }
}
