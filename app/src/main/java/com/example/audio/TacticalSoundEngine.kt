package com.example.audio

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Random
import kotlin.math.sin

object TacticalSoundEngine {
    private const val SAMPLE_RATE = 16000
    var soundEffectsEnabled = true
    var soundVolume: Float = 0.5f // 0.0 to 1.0 (static level low by default)

    private val noiseGen = Random()

    private suspend fun playBuffer(buffer: ShortArray) = withContext(Dispatchers.IO) {
        if (!soundEffectsEnabled || soundVolume <= 0f) return@withContext
        try {
            val adjustedBuffer = ShortArray(buffer.size)
            for (i in buffer.indices) {
                adjustedBuffer[i] = (buffer[i] * soundVolume).toInt().toShort()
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
                .setBufferSizeInBytes(adjustedBuffer.size * 2)
                .setTransferMode(AudioTrack.MODE_STATIC)
                .build()

            audioTrack.write(adjustedBuffer, 0, adjustedBuffer.size)
            audioTrack.play()
            Thread.sleep(((buffer.size * 1000L) / SAMPLE_RATE) + 20L)
            audioTrack.stop()
            audioTrack.release()
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    suspend fun playPowerOn() {
        playConnectTone(true)
    }

    // 1. TX Start Beep
    suspend fun playTxStartBeep() {
        val durationMs = 120
        val numSamples = (SAMPLE_RATE * durationMs) / 1000
        val buffer = ShortArray(numSamples)
        val freq = 1050.0
        val omega = 2.0 * Math.PI * freq / SAMPLE_RATE
        for (i in 0 until numSamples) {
            val envelope = if (i < 1000) i / 1000.0 else if (i > numSamples - 1000) (numSamples - i) / 1000.0 else 1.0
            buffer[i] = (sin(i * omega) * 16383.0 * envelope).toInt().toShort()
        }
        playBuffer(buffer)
    }

    // 2. Roger Beep + Short Static Tail
    suspend fun playRogerBeep() {
        val toneDurationMs = 180
        val staticDurationMs = 120
        val totalSamples = (SAMPLE_RATE * (toneDurationMs + staticDurationMs)) / 1000
        val buffer = ShortArray(totalSamples)
        val freq = 880.0
        val omega = 2.0 * Math.PI * freq / SAMPLE_RATE
        val toneSamples = (SAMPLE_RATE * toneDurationMs) / 1000

        for (i in 0 until totalSamples) {
            if (i < toneSamples) {
                val sample = (sin(i * omega) * 14000.0).toInt().toShort()
                buffer[i] = sample
            } else {
                // White noise static tail
                val noise = ((noiseGen.nextDouble() * 2.0 - 1.0) * 8000.0).toInt().toShort()
                buffer[i] = noise
            }
        }
        playBuffer(buffer)
    }

    // 3. Squelch Open (click + noise burst)
    suspend fun playSquelchOpen() {
        val durationMs = 90
        val numSamples = (SAMPLE_RATE * durationMs) / 1000
        val buffer = ShortArray(numSamples)
        for (i in 0 until numSamples) {
            val noise = ((noiseGen.nextDouble() * 2.0 - 1.0) * 10000.0).toInt().toShort()
            buffer[i] = noise
        }
        playBuffer(buffer)
    }

    // 4. Squelch Close (noise tail)
    suspend fun playSquelchClose() {
        val durationMs = 110
        val numSamples = (SAMPLE_RATE * durationMs) / 1000
        val buffer = ShortArray(numSamples)
        for (i in 0 until numSamples) {
            val fade = (numSamples - i).toDouble() / numSamples
            val noise = ((noiseGen.nextDouble() * 2.0 - 1.0) * 8000.0 * fade).toInt().toShort()
            buffer[i] = noise
        }
        playBuffer(buffer)
    }

    // 7. Radio Chatter (garbled voice effect when switching channels)
    suspend fun playRadioChatter() {
        val durationMs = 350
        val numSamples = (SAMPLE_RATE * durationMs) / 1000
        val buffer = ShortArray(numSamples)
        val freq = 400.0
        for (i in 0 until numSamples) {
            val modFreq = freq + (noiseGen.nextDouble() * 300.0)
            val omega = 2.0 * Math.PI * modFreq / SAMPLE_RATE
            val sample = (sin(i * omega) * (noiseGen.nextDouble() * 8000.0)).toInt().toShort()
            buffer[i] = sample
        }
        playBuffer(buffer)
    }

    // 8. Channel Connect/Disconnect
    suspend fun playConnectTone(connected: Boolean) {
        val freqs = if (connected) listOf(523.25 to 100, 659.25 to 100, 783.99 to 150) else listOf(783.99 to 100, 523.25 to 150)
        val totalMs = freqs.sumOf { it.second }
        val numSamples = (SAMPLE_RATE * totalMs) / 1000
        val buffer = ShortArray(numSamples)
        var idx = 0
        for ((f, d) in freqs) {
            val sCount = (SAMPLE_RATE * d) / 1000
            val omega = 2.0 * Math.PI * f / SAMPLE_RATE
            for (i in 0 until sCount) {
                if (idx < buffer.size) {
                    buffer[idx++] = (sin(i * omega) * 12000.0).toInt().toShort()
                }
            }
        }
        playBuffer(buffer)
    }
}
