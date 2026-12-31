package com.example.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.audio.AudioHandler
import com.example.data.GitHubCommsRepository
import com.example.data.PeerDevice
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
    private val gitHubRepo = GitHubCommsRepository(application)
    private val audioHandler = AudioHandler(application)

    private val _channels = MutableStateFlow<List<TacticalChannel>>(emptyList())
    val channels: StateFlow<List<TacticalChannel>> = _channels.asStateFlow()

    private val _activeChannel = MutableStateFlow(TacticalChannel())
    val activeChannel: StateFlow<TacticalChannel> = _activeChannel.asStateFlow()

    private val _messages = MutableStateFlow<List<TacticalMessage>>(emptyList())
    val messages: StateFlow<List<TacticalMessage>> = _messages.asStateFlow()

    private val _isTransmitting = MutableStateFlow(false)
    val isTransmitting: StateFlow<Boolean> = _isTransmitting.asStateFlow()

    private val _peers = MutableStateFlow<List<PeerDevice>>(emptyList())
    val peers: StateFlow<List<PeerDevice>> = _peers.asStateFlow()

    private val _isScanning = MutableStateFlow(false)
    val isScanning: StateFlow<Boolean> = _isScanning.asStateFlow()

    private val _encryptionEnabled = MutableStateFlow(true)
    val encryptionEnabled: StateFlow<Boolean> = _encryptionEnabled.asStateFlow()

    private val _squelchLevel = MutableStateFlow(3)
    val squelchLevel: StateFlow<Int> = _squelchLevel.asStateFlow()

    private val _voxEnabled = MutableStateFlow(false)
    val voxEnabled: StateFlow<Boolean> = _voxEnabled.asStateFlow()

    private val _fhssEnabled = MutableStateFlow(true)
    val fhssEnabled: StateFlow<Boolean> = _fhssEnabled.asStateFlow()

    private val _scramblerEnabled = MutableStateFlow(true)
    val scramblerEnabled: StateFlow<Boolean> = _scramblerEnabled.asStateFlow()

    private val _useGitHubComms = MutableStateFlow(false)
    val useGitHubComms: StateFlow<Boolean> = _useGitHubComms.asStateFlow()

    val repoOwnerState = MutableStateFlow("")
    val repoNameState = MutableStateFlow("")
    val tokenState = MutableStateFlow("")

    private var messageCollectionJob: Job? = null

    init {
        loadChannels()
    }

    fun loadChannels() {
        viewModelScope.launch {
            val list = listOf(
                TacticalChannel("ch_01", "CH-01 ALPHA (SECURE)", "446.000 MHz", "UHF COMBAT", true, 6, "Primary global tactical comms net."),
                TacticalChannel("ch_02", "CH-02 BRAVO (RECON)", "145.500 MHz", "VHF SECURE", true, 4, "Reconnaissance operative channel."),
                TacticalChannel("ch_03", "CH-03 OMEGA (COVERT)", "27.555 MHz", "HF LONG-RANGE", true, 3, "High-priority intelligence dispatch."),
                TacticalChannel("ch_04", "CH-04 GHOST (QUANTUM)", "1420.0 MHz", "SAT-UPLINK", true, 8, "Quantum encrypted satellite relay."),
                TacticalChannel("ch_05", "CH-05 RAPID (LOCAL)", "433.920 MHz", "ISM BAND", false, 12, "Open local tactical frequency.")
            )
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
        if (_useGitHubComms.value) {
            messageCollectionJob = viewModelScope.launch {
                val gitMsgs = gitHubRepo.fetchMessagesFromGitHub(channelId)
                _messages.value = gitMsgs
            }
        } else {
            messageCollectionJob = viewModelScope.launch {
                repository.getMessagesFlow(channelId).collect { msgList ->
                    _messages.value = msgList
                }
            }
        }
    }

    fun configureGitHub(owner: String, repo: String, branch: String, token: String) {
        gitHubRepo.repoOwner = owner
        gitHubRepo.repoName = repo
        gitHubRepo.repoBranch = branch
        gitHubRepo.githubToken = token
        repoOwnerState.value = owner
        repoNameState.value = repo
        tokenState.value = token
        _useGitHubComms.value = owner.isNotBlank() && repo.isNotBlank()
        refreshMessages()
    }

    fun toggleGitHubMode(enabled: Boolean) {
        _useGitHubComms.value = enabled
        refreshMessages()
    }

    fun hasRecordPermission(): Boolean {
        return audioHandler.hasRecordPermission()
    }

    fun startPTT() {
        if (!audioHandler.hasRecordPermission()) return
        _isTransmitting.value = true
        audioHandler.startRecording { encodedAudio ->
            // Audio chunk ready
        }
    }

    fun stopPTT() {
        if (!_isTransmitting.value) return
        _isTransmitting.value = false
        audioHandler.stopRecording { encodedAudio ->
            if (encodedAudio.isNotEmpty()) {
                viewModelScope.launch {
                    val msg = TacticalMessage(
                        id = "",
                        channelId = _activeChannel.value.id,
                        senderId = repository.currentUserId,
                        senderName = repository.currentUserName,
                        text = if (_scramblerEnabled.value) "[SCRAMBLED VOICE STREAM]" else "[VOICE TRANSMISSION]",
                        audioBase64 = encodedAudio,
                        timestamp = System.currentTimeMillis(),
                        type = "VOICE",
                        isEncrypted = _encryptionEnabled.value
                    )
                    if (_useGitHubComms.value) {
                        gitHubRepo.pushMessageToGitHub(_activeChannel.value.id, msg)
                        refreshMessages()
                    } else {
                        repository.sendMessage(_activeChannel.value.id, msg.text, encodedAudio, "VOICE", _encryptionEnabled.value)
                    }
                }
            }
        }
    }

    fun triggerSOS() {
        viewModelScope.launch {
            val sosMsg = TacticalMessage(
                id = "",
                channelId = _activeChannel.value.id,
                senderId = repository.currentUserId,
                senderName = repository.currentUserName,
                text = "!! EMERGENCY S.O.S BEACON BROADCASTED !!",
                audioBase64 = "",
                timestamp = System.currentTimeMillis(),
                type = "SOS",
                isEncrypted = true
            )
            if (_useGitHubComms.value) {
                gitHubRepo.pushMessageToGitHub(_activeChannel.value.id, sosMsg)
                refreshMessages()
            } else {
                repository.sendMessage(_activeChannel.value.id, sosMsg.text, "", "SOS", true)
            }
        }
    }

    fun playMessageAudio(message: TacticalMessage) {
        if (message.audioBase64.isNotEmpty()) {
            viewModelScope.launch {
                audioHandler.playAudio(message.audioBase64)
            }
        }
    }

    fun sendTextCommand(text: String) {
        if (text.isBlank()) return
        viewModelScope.launch {
            val msg = TacticalMessage(
                id = "",
                channelId = _activeChannel.value.id,
                senderId = repository.currentUserId,
                senderName = repository.currentUserName,
                text = text,
                audioBase64 = "",
                timestamp = System.currentTimeMillis(),
                type = "TEXT",
                isEncrypted = _encryptionEnabled.value
            )
            if (_useGitHubComms.value) {
                gitHubRepo.pushMessageToGitHub(_activeChannel.value.id, msg)
                refreshMessages()
            } else {
                repository.sendMessage(_activeChannel.value.id, text, "", "TEXT", _encryptionEnabled.value)
            }
        }
    }

    fun scanRadar() {
        viewModelScope.launch {
            _isScanning.value = true
            kotlinx.coroutines.delay(1200)
            _peers.value = repository.scanNearbyPeers()
            _isScanning.value = false
        }
    }

    fun toggleEncryption() {
        _encryptionEnabled.value = !_encryptionEnabled.value
    }

    fun setSquelch(level: Int) {
        _squelchLevel.value = level
    }

    fun toggleVox() {
        _voxEnabled.value = !_voxEnabled.value
    }

    fun toggleFhss() {
        _fhssEnabled.value = !_fhssEnabled.value
    }

    fun toggleScrambler() {
        _scramblerEnabled.value = !_scramblerEnabled.value
    }
}
