package com.example.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.audio.AudioHandler
import com.example.data.TacticalChannel
import com.example.data.TacticalMessage
import com.example.data.TacticalRepository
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

    private val _channelPassphrases = mutableMapOf<String, String>()

    var currentPassphrase: String
        get() = _channelPassphrases[_activeChannel.value.id] ?: ""
        set(value) {
            _channelPassphrases[_activeChannel.value.id] = value
            refreshMessages()
        }

    var agentName: String
        get() = repository.currentUserName
        set(value) {
            repository.currentUserName = value
        }

    private var messageCollectionJob: Job? = null
    private val playedMessageIds = mutableSetOf<String>()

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
        refreshMessages()
    }

    fun refreshMessages() {
        messageCollectionJob?.cancel()
        val channelId = _activeChannel.value.id
        val passphrase = currentPassphrase
        messageCollectionJob = viewModelScope.launch {
            repository.getMessagesFlow(channelId, passphrase).collect { msgList ->
                // Auto-play new incoming voice messages from other users
                for (msg in msgList) {
                    if (msg.senderId != repository.currentUserId &&
                        msg.audioBase64.isNotBlank() &&
                        msg.audioBase64 != "cannot decrypt" &&
                        !playedMessageIds.contains(msg.id)
                    ) {
                        playedMessageIds.add(msg.id)
                        audioHandler.playAudio(msg.audioBase64)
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
        _isTransmitting.value = true
        audioHandler.startRecording()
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
                        passphrase = currentPassphrase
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
            val result = repository.sendMessage(
                channelId = _activeChannel.value.id,
                text = "!! EMERGENCY S.O.S BEACON BROADCASTED (Note: Internet message only, does not contact emergency services) !!",
                audioBase64 = "",
                type = "SOS",
                passphrase = currentPassphrase
            )
            if (result.isFailure) {
                _errorMessage.value = "SOS failed: ${result.exceptionOrNull()?.localizedMessage}"
            }
        }
    }

    fun playMessageAudio(message: TacticalMessage) {
        if (message.audioBase64.isNotBlank() && message.audioBase64 != "cannot decrypt") {
            viewModelScope.launch {
                audioHandler.playAudio(message.audioBase64)
            }
        }
    }

    fun sendTextCommand(text: String) {
        if (text.isBlank()) return
        viewModelScope.launch {
            val result = repository.sendMessage(
                channelId = _activeChannel.value.id,
                text = text,
                audioBase64 = "",
                type = "TEXT",
                passphrase = currentPassphrase
            )
            if (result.isFailure) {
                _errorMessage.value = "Message send failed: ${result.exceptionOrNull()?.localizedMessage}"
            }
        }
    }
}
