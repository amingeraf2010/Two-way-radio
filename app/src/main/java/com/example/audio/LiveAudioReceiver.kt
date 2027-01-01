package com.example.audio

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.util.Log
import kotlinx.coroutines.*
import java.util.concurrent.ConcurrentLinkedQueue

class LiveAudioReceiver {
    private var audioTrack: AudioTrack? = null
    private var playbackJob: Job? = null
    private val chunkQueue = ConcurrentLinkedQueue<ByteArray>()
    private var isPlaying = false

    private val sampleRate = 16000
    private val channelConfig = AudioFormat.CHANNEL_OUT_MONO
    private val audioFormat = AudioFormat.ENCODING_PCM_16BIT

    fun startPlayback() {
        if (isPlaying) return

        try {
            val bufferSize = AudioTrack.getMinBufferSize(sampleRate, channelConfig, audioFormat)
            
            audioTrack = AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .build()
                )
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setEncoding(audioFormat)
                        .setSampleRate(sampleRate)
                        .setChannelMask(channelConfig)
                        .build()
                )
                .setBufferSizeInBytes(bufferSize * 2)
                .setTransferMode(AudioTrack.MODE_STREAM)
                .build()

            audioTrack?.play()
            isPlaying = true

            playbackJob = CoroutineScope(Dispatchers.IO).launch {
                while (isPlaying && isActive) {
                    val chunk = chunkQueue.poll()
                    if (chunk != null) {
                        audioTrack?.write(chunk, 0, chunk.size)
                    } else {
                        delay(10) // اگر چانکی نیست، کمی صبر کن
                    }
                }
            }
        } catch (e: Exception) {
            Log.e("LiveAudioReceiver", "Failed to start playback", e)
            isPlaying = false
        }
    }

    fun addChunk(chunk: ByteArray) {
        chunkQueue.add(chunk)
    }

    fun stopPlayback() {
        isPlaying = false
        playbackJob?.cancel()
        chunkQueue.clear()
        try {
            audioTrack?.stop()
            audioTrack?.release()
        } catch (e: Exception) {
            Log.e("LiveAudioReceiver", "Error stopping playback", e)
        }
        audioTrack = null
    }
}
