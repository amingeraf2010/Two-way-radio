package com.example.audio

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.media.MediaPlayer
import android.media.MediaRecorder
import android.util.Base64
import androidx.core.content.ContextCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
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
        withContext(Dispatchers.IO) {
            var tempFile: File? = null
            try {
                // Play squelch open sound
                TacticalSoundEngine.playSquelchOpen()

                val bytes = Base64.decode(base64Data, Base64.NO_WRAP)
                tempFile = File.createTempFile("play_", ".m4a", context.cacheDir)
                tempFile.writeBytes(bytes)

                val player = MediaPlayer().apply {
                    setDataSource(tempFile.absolutePath)
                    // Apply volume incorporating soundVolume
                    val vol = if (TacticalSoundEngine.soundEffectsEnabled) TacticalSoundEngine.soundVolume else 1.0f
                    setVolume(vol, vol)
                    prepare()
                    start()
                }
                while (player.isPlaying) {
                    Thread.sleep(100)
                }
                player.release()
                tempFile.delete()

                // Play squelch close sound
                TacticalSoundEngine.playSquelchClose()
            } catch (e: Exception) {
                e.printStackTrace()
                tempFile?.delete()
                try {
                    TacticalSoundEngine.playSquelchClose()
                } catch (_: Exception) {}
            }
        }
    }
}
