package com.example.ui

import android.app.Application
import android.content.Intent
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.audio.AudioHandler
import com.example.audio.RadioSoundPlayer
import com.example.audio.TacticalSoundEngine
import com.example.data.TacticalChannel
import com.example.data.TacticalMessage
import com.example.data.TacticalRepository
import com.example.service.RadioForegroundService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

class RadioViewModel(application: Application) : AndroidViewModel(application) {
    private val repository = TacticalRepository(application)
    private val audioHandler = AudioHandler(application)

    private val _channels = MutableStateFlow<List<TacticalChannel>>(emptyList())
    val channels: StateFlow<List<TacticalChannel>> = _channels.asStateFlow()

    private val _activeChannel = MutableStateFlow(TacticalChannel())
    val activeChannel: StateFlow<TacticalChannel> = _activeChannel.asStateFlow()

    private val _messages = MutableStateFlow<List<TacticalMessage>>(emptyList())
    val messages: StateFlow<List<TacticalMessage>> = _messages.asStateFlow()

    private val _isTransmitting = MutableStateFlow(false)
    val isTransmitting: StateFlow<Boolean> = _isTransmitting.asStateFlow()

    private val _errorMessage = MutableStateFlow<String?>(null)
    val errorMessage: StateFlow<String?> = _errorMessage.asStateFlow()

    // Sound settings state
    private val _soundEffectsEnabled = MutableStateFlow(true)
    val soundEffectsEnabled: StateFlow<Boolean> = _soundEffectsEnabled.asStateFlow()

    private val _soundVolume = MutableStateFlow(0.5f)
    val soundVolume: StateFlow<Float> = _soundVolume.asStateFlow()

    private val _appliedPassphrases = mutableMapOf<String, String>()
    var inputPassphrase: String = ""

    val currentPassphrase: String
        get() = _appliedPassphrases[_activeChannel.value.id] ?: ""

    var agentName: String
        get() = repository.currentUserName
        set(value) {
            repository.currentUserName = value
        }

    private var messageCollectionJob: Job? = null
    private val seenMessageIds = mutableSetOf<String>()
    private var isFirstSnapshot = true

    // Single consumer audio queue for sequential non-overlapping playback
    private val audioQueue = Channel<String>(Channel.UNLIMITED)
    private var audioQueueJob: Job? = null
    private var pttPressJob: Job? = null

    init {
        viewModelScope.launch {
            TacticalSoundEngine.playPowerOn()
        }
        startAudioQueueConsumer()
        initializeAuthAndLoad()
    }

    private fun startAudioQueueConsumer() {
        audioQueueJob?.cancel()
        audioQueueJob = viewModelScope.launch(Dispatchers.IO) {
            for (audioBase64 in audioQueue) {
                if (audioBase64.isNotBlank() && audioBase64 != "cannot decrypt") {
                    audioHandler.playAudio(audioBase64)
                }
            }
        }
    }

    private fun initializeAuthAndLoad() {
        viewModelScope.launch {
            val result = repository.ensureSignedIn()
            if (result.isFailure) {
                _errorMessage.value = "Authentication failed: ${result.exceptionOrNull()?.localizedMessage}"
            }
            loadChannels()
        }
    }

    fun loadChannels() {
        viewModelScope.launch {
            val list = repository.getChannels()
            _channels.value = list
            if (list.isNotEmpty()) {
                selectChannel(list[0])
            }
        }
    }

    fun selectChannel(channel: TacticalChannel) {
        _activeChannel.value = channel
        isFirstSnapshot = true
        seenMessageIds.clear()
        inputPassphrase = currentPassphrase
        while (audioQueue.tryReceive().isSuccess) { }
        refreshMessages()
        updateForegroundService()

        viewModelScope.launch {
            TacticalSoundEngine.playRadioChatter()
        }
    }

    fun applyPassphrase(passphrase: String) {
        _appliedPassphrases[_activeChannel.value.id] = passphrase
        isFirstSnapshot = true
        seenMessageIds.clear()
        while (audioQueue.tryReceive().isSuccess) { }
        refreshMessages()
        updateForegroundService()
    }

    fun toggleSoundEffects(enabled: Boolean) {
        _soundEffectsEnabled.value = enabled
        TacticalSoundEngine.soundEffectsEnabled = enabled
    }

    fun setSoundVolume(volume: Float) {
        _soundVolume.value = volume
        TacticalSoundEngine.soundVolume = volume
    }

    private fun updateForegroundService() {
        try {
            val app = getApplication<Application>()
            val intent = Intent(app, RadioForegroundService::class.java).apply {
                action = RadioForegroundService.ACTION_START
                putExtra(RadioForegroundService.EXTRA_CHANNEL_ID, _activeChannel.value.id)
                putExtra(RadioForegroundService.EXTRA_PASSPHRASE, currentPassphrase)
            }
            ContextCompat.startForegroundService(app, intent)
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    fun refreshMessages() {
        messageCollectionJob?.cancel()
        val channelId = _activeChannel.value.id
        val passphrase = currentPassphrase
        messageCollectionJob = viewModelScope.launch {
            repository.getMessagesFlow(channelId, passphrase).collect { msgList ->
                if (isFirstSnapshot) {
                    for (msg in msgList) {
                        seenMessageIds.add(msg.id)
                    }
                    isFirstSnapshot = false
                } else {
                    for (msg in msgList) {
                        if (!seenMessageIds.contains(msg.id)) {
                            seenMessageIds.add(msg.id)
                            if (msg.senderId != repository.currentUserId) {
                                viewModelScope.launch {
                                    when (msg.type) {
                                        "SOS" -> RadioSoundPlayer.playSosAlarm()
                                        "CALL" -> RadioSoundPlayer.playCallRing()
                                        "TEXT" -> RadioSoundPlayer.playIncomingText()
                                        else -> {
                                            RadioSoundPlayer.playIncomingVoice()
                                            if (msg.audioBase64.isNotBlank() && msg.audioBase64 != "cannot decrypt") {
                                                audioQueue.send(msg.audioBase64)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                _messages.value = msgList
            }
        }
    }

    fun clearError() {
        _errorMessage.value = null
    }

    fun hasRecordPermission(): Boolean {
        return audioHandler.hasRecordPermission()
    }

    fun startPTT() {
        if (!audioHandler.hasRecordPermission()) return
        val active = _activeChannel.value
        if (active.isEncrypted && currentPassphrase.isBlank()) {
            _errorMessage.value = "Cannot transmit on private channel without a passphrase."
            return
        }

        // Microphone isolation rule: start recording AFTER start beep finishes.
        // If PTT is released before that, do not start recording.
        pttPressJob?.cancel()
        pttPressJob = viewModelScope.launch {
            TacticalSoundEngine.playTxStartBeep()
            // Check if still holding PTT
            if (_isTransmitting.value) {
                audioHandler.startRecording(
                    onMaxDurationReached = {
                        stopPTT()
                    }
                )
            }
        }
        _isTransmitting.value = true
    }

    fun stopPTT() {
        if (!_isTransmitting.value) return
        val wasHoldingLongEnough = pttPressJob?.isCompleted == true
        _isTransmitting.value = false
        pttPressJob?.cancel()

        viewModelScope.launch {
            TacticalSoundEngine.playRogerBeep()
        }

        if (wasHoldingLongEnough) {
            audioHandler.stopRecording { encodedAudio ->
                if (encodedAudio.isNotBlank()) {
                    viewModelScope.launch {
                        val result = repository.sendMessage(
                            channelId = _activeChannel.value.id,
                            text = "[VOICE TRANSMISSION]",
                            audioBase64 = encodedAudio,
                            type = "VOICE",
                            passphrase = currentPassphrase,
                            isChannelEncrypted = _activeChannel.value.isEncrypted
                        )
                        if (result.isFailure) {
                            _errorMessage.value = "Transmission failed: ${result.exceptionOrNull()?.localizedMessage}"
                        }
                    }
                } else {
                    _errorMessage.value = "Recording too short or exceeded 1MB limit."
                }
            }
        } else {
            // Released before start beep finished -> do not record
            audioHandler.stopRecording { }
        }
    }

    fun triggerSOS() {
        viewModelScope.launch {
            val active = _activeChannel.value
            if (active.isEncrypted && currentPassphrase.isBlank()) {
                _errorMessage.value = "Cannot send SOS on private channel without a passphrase."
                return@launch
            }

            RadioSoundPlayer.playSosAlarm()
            val result = repository.sendMessage(
                channelId = active.id,
                text = "!! EMERGENCY S.O.S (Channel broadcast only; does not contact emergency services) !!",
                audioBase64 = "",
                type = "SOS",
                passphrase = currentPassphrase,
                isChannelEncrypted = active.isEncrypted
            )
            if (result.isFailure) {
                _errorMessage.value = "SOS failed: ${result.exceptionOrNull()?.localizedMessage}"
            }
        }
    }

    fun triggerCall() {
        viewModelScope.launch {
            val active = _activeChannel.value
            if (active.isEncrypted && currentPassphrase.isBlank()) {
                _errorMessage.value = "Cannot send Call on private channel without a passphrase."
                return@launch
            }

            RadioSoundPlayer.playCallRing()
            val result = repository.sendMessage(
                channelId = active.id,
                text = "!! CALL / زنگ - Operative calling channel !!",
                audioBase64 = "",
                type = "CALL",
                passphrase = currentPassphrase,
                isChannelEncrypted = active.isEncrypted
            )
            if (result.isFailure) {
                _errorMessage.value = "Call failed: ${result.exceptionOrNull()?.localizedMessage}"
            }
        }
    }

    fun playMessageAudio(message: TacticalMessage) {
        if (message.audioBase64.isNotBlank() && message.audioBase64 != "cannot decrypt") {
            viewModelScope.launch {
                audioQueue.send(message.audioBase64)
            }
        }
    }

    fun sendTextCommand(text: String) {
        if (text.isBlank()) return
        viewModelScope.launch {
            val active = _activeChannel.value
            if (active.isEncrypted && currentPassphrase.isBlank()) {
                _errorMessage.value = "Cannot send message on private channel without a passphrase."
                return@launch
            }

            RadioSoundPlayer.playIncomingText()
            val result = repository.sendMessage(
                channelId = active.id,
                text = text,
                audioBase64 = "",
                type = "TEXT",
                passphrase = currentPassphrase,
                isChannelEncrypted = active.isEncrypted
            )
            if (result.isFailure) {
                _errorMessage.value = "Message send failed: ${result.exceptionOrNull()?.localizedMessage}"
            }
        }
    }

    override fun onCleared() {
        audioQueueJob?.cancel()
        try {
            val app = getApplication<Application>()
            val intent = Intent(app, RadioForegroundService::class.java).apply {
                action = RadioForegroundService.ACTION_STOP
            }
            app.startService(intent)
        } catch (e: Exception) {
            e.printStackTrace()
        }
        super.onCleared()
    }
}
