package com.example.audio

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.sin

object RadioSoundPlayer {
    private const val SAMPLE_RATE = 16000

    private suspend fun playTone(freqs: List<Pair<Double, Int>>, alarm: Boolean = false) = withContext(Dispatchers.IO) {
        // Calls and SOS stay audible even when effects are off
        if (!alarm && !TacticalSoundEngine.soundEffectsEnabled) return@withContext
        val level = if (alarm) 1.0 else TacticalSoundEngine.soundVolume.toDouble()
        try {
            val totalDurationMs = freqs.sumOf { it.second }
            val numSamples = (SAMPLE_RATE * totalDurationMs) / 1000
            val buffer = ShortArray(numSamples)
            var sampleIndex = 0

            for ((freq, durationMs) in freqs) {
                val samplesForTone = (SAMPLE_RATE * durationMs) / 1000
                val omega = 2.0 * Math.PI * freq / SAMPLE_RATE
                for (i in 0 until samplesForTone) {
                    val sample = (sin(i * omega) * 16383.0 * level).toInt().toShort()
                    if (sampleIndex < buffer.size) {
                        buffer[sampleIndex++] = sample
                    }
                }
            }

            val audioTrack = AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build()
                )
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setSampleRate(SAMPLE_RATE)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                        .build()
                )
                .setBufferSizeInBytes(buffer.size * 2)
                .setTransferMode(AudioTrack.MODE_STATIC)
                .build()

            audioTrack.write(buffer, 0, buffer.size)
            audioTrack.play()
            Thread.sleep(totalDurationMs.toLong() + 50L)
            audioTrack.stop()
            audioTrack.release()
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    suspend fun playPowerOn() {
        playTone(listOf(440.0 to 100, 554.37 to 100, 659.25 to 150))
    }

    suspend fun playPttPress() {
        playTone(listOf(880.0 to 60))
    }

    suspend fun playPttRelease() {
        playTone(listOf(1046.5 to 80, 784.0 to 120))
    }

    suspend fun playIncomingVoice() {
        playTone(listOf(587.33 to 80, 880.0 to 80))
    }

    suspend fun playIncomingText() {
        playTone(listOf(784.0 to 100))
    }

    suspend fun playCallRing() {
        playTone(List(3) { listOf(950.0 to 300, 1250.0 to 300, 0.0 to 400) }.flatten(), alarm = true)
    }

    suspend fun playSosAlarm() {
        val list = mutableListOf<Pair<Double, Int>>()
        repeat(3) {
            list.add(750.0 to 300)
            list.add(0.0 to 100)
        }
        playTone(list, alarm = true)
    }
}
