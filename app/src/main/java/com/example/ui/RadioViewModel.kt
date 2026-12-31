package com.example.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.audio.AudioHandler
import com.example.data.TacticalChannel
import com.example.data.TacticalMessage
import com.example.data.TacticalRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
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

    init {
        initializeAuthAndLoad()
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
        refreshMessages()
    }

    fun applyPassphrase(passphrase: String) {
        _appliedPassphrases[_activeChannel.value.id] = passphrase
        isFirstSnapshot = true
        seenMessageIds.clear()
        refreshMessages()
    }

    fun refreshMessages() {
        messageCollectionJob?.cancel()
        val channelId = _activeChannel.value.id
        val passphrase = currentPassphrase
        messageCollectionJob = viewModelScope.launch {
            repository.getMessagesFlow(channelId, passphrase).collect { msgList ->
                // First snapshot is treated as history
                if (isFirstSnapshot) {
                    for (msg in msgList) {
                        seenMessageIds.add(msg.id)
                    }
                    isFirstSnapshot = false
                } else {
                    // Check for newly added messages after initial snapshot
                    for (msg in msgList) {
                        if (!seenMessageIds.contains(msg.id)) {
                            seenMessageIds.add(msg.id)
                            // Auto-play new incoming voice messages from other users in separate background coroutine queue
                            if (msg.senderId != repository.currentUserId &&
                                msg.audioBase64.isNotBlank() &&
                                msg.audioBase64 != "cannot decrypt"
                            ) {
                                viewModelScope.launch(Dispatchers.IO) {
                                    audioHandler.playAudio(msg.audioBase64)
                                }
                            }
                        }
                    }
                }
                // Message list updates immediately without blocking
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

        _isTransmitting.value = true
        audioHandler.startRecording(
            onMaxDurationReached = {
                stopPTT()
            }
        )
    }

    fun stopPTT() {
        if (!_isTransmitting.value) return
        _isTransmitting.value = false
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
                _errorMessage.value = "Recording failed or exceeded 1MB limit."
            }
        }
    }

    fun triggerSOS() {
        viewModelScope.launch {
            val active = _activeChannel.value
            if (active.isEncrypted && currentPassphrase.isBlank()) {
                _errorMessage.value = "Cannot send SOS on private channel without a passphrase."
                return@launch
            }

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

    fun playMessageAudio(message: TacticalMessage) {
        if (message.audioBase64.isNotBlank() && message.audioBase64 != "cannot decrypt") {
            viewModelScope.launch(Dispatchers.IO) {
                audioHandler.playAudio(message.audioBase64)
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
}
