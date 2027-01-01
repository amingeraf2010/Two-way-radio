package com.example.audio

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioFormat
import android.media.AudioTrack
import android.media.audiofx.Equalizer
import android.media.MediaPlayer
import android.media.MediaRecorder
import android.util.Base64
import androidx.core.content.ContextCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlin.random.Random
import java.io.File

class AudioHandler(private val context: Context) {
    private var mediaRecorder: MediaRecorder? = null
    private var outputFile: File? = null
    private var isRecording = false

    fun hasRecordPermission(): Boolean {
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
    }

    fun startRecording(onMaxDurationReached: () -> Unit) {
        if (!hasRecordPermission()) return
        try {
            outputFile = File(context.cacheDir, "tac_audio_${System.currentTimeMillis()}.m4a")
            mediaRecorder = MediaRecorder().apply {
                setAudioSource(MediaRecorder.AudioSource.MIC)
                setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
                setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
                setAudioEncodingBitRate(24000) // 24 kbps
                setAudioSamplingRate(16000)
                setMaxDuration(60000) // 60 seconds limit
                setOnInfoListener { _, what, _ ->
                    if (what == MediaRecorder.MEDIA_RECORDER_INFO_MAX_DURATION_REACHED) {
                        onMaxDurationReached()
                    }
                }
                setOutputFile(outputFile!!.absolutePath)
                prepare()
                start()
            }
            isRecording = true
        } catch (e: Exception) {
            e.printStackTrace()
            isRecording = false
        }
    }

    fun stopRecording(onComplete: (String) -> Unit) {
        if (!isRecording) {
            onComplete("")
            return
        }
        try {
            mediaRecorder?.stop()
            mediaRecorder?.release()
            mediaRecorder = null
            isRecording = false

            outputFile?.let { file ->
                if (file.exists() && file.length() > 0 && file.length() < 1048576) { // under 1 MB
                    val bytes = file.readBytes()
                    val encoded = Base64.encodeToString(bytes, Base64.NO_WRAP)
                    file.delete()
                    onComplete(encoded)
                } else {
                    file.delete()
                    onComplete("")
                }
            } ?: onComplete("")
        } catch (e: Exception) {
            e.printStackTrace()
            isRecording = false
            onComplete("")
        }
    }

    suspend fun playAudio(base64Data: String) {
        if (base64Data.isEmpty() || base64Data == "cannot decrypt") return
        // Shared by the screen and the background service, so voices never overlap
        playLock.withLock {
            withContext(Dispatchers.IO) {
                var tempFile: File? = null
                var player: MediaPlayer? = null
                var filter: Equalizer? = null
                var static: AudioTrack? = null
                try {
                    val file = File.createTempFile("play_", ".m4a", context.cacheDir)
                    tempFile = file
                    file.writeBytes(Base64.decode(base64Data, Base64.NO_WRAP))
                    TacticalSoundEngine.playSquelchOpen()

                    val media = MediaPlayer()
                    player = media
                    media.setDataSource(file.absolutePath)
                    media.prepare()
                    if (TacticalSoundEngine.soundEffectsEnabled) {
                        filter = radioFilter(media.audioSessionId)
                        static = startStatic()
                    }
                    media.start()
                    while (media.isPlaying) {
                        delay(100)
                    }
                    static?.pause()
                    TacticalSoundEngine.playSquelchClose()
                } catch (e: Exception) {
                    e.printStackTrace()
                } finally {
                    static?.release()
                    filter?.release()
                    player?.release()
                    tempFile?.delete()
                }
            }
        }
    }

    /** Cuts the bands outside roughly 300-3000 Hz, as far as the phone's equalizer allows. */
    private fun radioFilter(sessionId: Int): Equalizer? = try {
        Equalizer(0, sessionId).apply {
            val lowest = bandLevelRange[0]
            for (i in 0 until numberOfBands.toInt()) {
                val hz = getCenterFreq(i.toShort()) / 1000
                if (hz < 300 || hz > 3000) setBandLevel(i.toShort(), lowest)
            }
            enabled = true
        }
    } catch (e: Exception) {
        null
    }

    /** Very quiet looping hiss behind the voice. */
    private fun startStatic(): AudioTrack? = try {
        val level = (700 * TacticalSoundEngine.soundVolume).toInt()
        val noise = ShortArray(16000) { Random.nextInt(-level, level + 1).toShort() }
        AudioTrack.Builder()
            .setAudioFormat(
                AudioFormat.Builder()
                    .setSampleRate(16000)
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                    .build()
            )
            .setTransferMode(AudioTrack.MODE_STATIC)
            .setBufferSizeInBytes(noise.size * 2)
            .build()
            .apply {
                write(noise, 0, noise.size)
                setLoopPoints(0, noise.size, -1)
                play()
            }
    } catch (e: Exception) {
        null
    }

    companion object {
        private val playLock = Mutex()
    }
}
