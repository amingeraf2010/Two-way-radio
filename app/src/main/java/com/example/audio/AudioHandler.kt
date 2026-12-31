package com.example.audio

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.AudioTrack
import android.media.MediaRecorder
import android.util.Base64
import androidx.core.content.ContextCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer

class AudioHandler(private val context: Context) {
    private val sampleRate = 16000
    private val channelConfigIn = AudioFormat.CHANNEL_IN_MONO
    private val channelConfigOut = AudioFormat.CHANNEL_OUT_MONO
    private val audioFormat = AudioFormat.ENCODING_PCM_16BIT

    private var audioRecord: AudioRecord? = null
    private var isRecording = false
    private var recordingThread: Thread? = null
    private val recordedBytes = ByteArrayOutputStream()

    fun hasRecordPermission(): Boolean {
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
    }

    fun startRecording(onChunkReady: (String) -> Unit) {
        if (!hasRecordPermission()) return
        val bufferSize = AudioRecord.getMinBufferSize(sampleRate, channelConfigIn, audioFormat)
        try {
            audioRecord = AudioRecord(
                MediaRecorder.AudioSource.MIC,
                sampleRate,
                channelConfigIn,
                audioFormat,
                bufferSize * 2
            )
            recordedBytes.reset()
            audioRecord?.startRecording()
            isRecording = true

            recordingThread = Thread {
                val buffer = ByteArray(bufferSize)
                while (isRecording) {
                    val read = audioRecord?.read(buffer, 0, buffer.size) ?: 0
                    if (read > 0) {
                        recordedBytes.write(buffer, 0, read)
                    }
                }
            }
            recordingThread?.start()
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    fun stopRecording(onComplete: (String) -> Unit) {
        isRecording = false
        try {
            recordingThread?.join(500)
            audioRecord?.stop()
            audioRecord?.release()
            audioRecord = null
        } catch (e: Exception) {
            e.printStackTrace()
        }

        val data = recordedBytes.toByteArray()
        if (data.isNotEmpty()) {
            val encoded = Base64.encodeToString(data, Base64.DEFAULT)
            onComplete(encoded)
        } else {
            onComplete("")
        }
    }

    suspend fun playAudio(base64Data: String) {
        if (base64Data.isEmpty()) return
        withContext(Dispatchers.IO) {
            try {
                val audioData = Base64.decode(base64Data, Base64.DEFAULT)
                val bufferSize = AudioTrack.getMinBufferSize(sampleRate, channelConfigOut, audioFormat)
                val audioTrack = AudioTrack.Builder()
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
                            .setChannelMask(channelConfigOut)
                            .build()
                    )
                    .setBufferSizeInBytes(bufferSize.coerceAtLeast(audioData.size))
                    .setTransferMode(AudioTrack.MODE_STATIC)
                    .build()

                audioTrack.write(audioData, 0, audioData.size)
                audioTrack.play()
                // Wait for playback completion approx
                val durationMs = (audioData.size.toFloat() / (sampleRate * 2)) * 1000
                Thread.sleep(durationMs.toLong().coerceAtLeast(200L))
                audioTrack.stop()
                audioTrack.release()
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
    }
}
