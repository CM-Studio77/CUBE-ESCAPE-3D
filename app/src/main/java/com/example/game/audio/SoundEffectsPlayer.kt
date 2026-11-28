package com.example.game.audio

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin

/**
 * Lightweight zero-asset procedural PCM audio synthesizer for tactile puzzle chimes.
 */
class SoundEffectsPlayer {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val sampleRate = 22050

    // Warm C-major pentatonic scale frequencies for rising combo streaks
    private val pentatonic = doubleArrayOf(
        523.25, // C5
        587.33, // D5
        659.25, // E5
        783.99, // G5
        880.00, // A5
        1046.50, // C6
        1174.66, // D6
        1318.51  // E6
    )

    fun playLaunch(streak: Int) {
        val baseFreq = pentatonic[(streak - 1).coerceIn(0, pentatonic.lastIndex)]
        scope.launch {
            playTone(
                startFreq = baseFreq * 0.94,
                endFreq = baseFreq * 1.18,
                durationMs = 145,
                volume = 0.28,
                decay = 11.0
            )
        }
    }

    fun playBlocked() {
        scope.launch {
            playTone(
                startFreq = 195.0,
                endFreq = 120.0,
                durationMs = 110,
                volume = 0.30,
                decay = 16.0
            )
        }
    }

    fun playHint() {
        scope.launch {
            playTone(
                startFreq = 740.0,
                endFreq = 987.77,
                durationMs = 160,
                volume = 0.22,
                decay = 9.5
            )
        }
    }

    fun playVictory() {
        scope.launch {
            val chord = doubleArrayOf(523.25, 659.25, 783.99, 1046.50)
            val totalMs = 520
            val count = (sampleRate * totalMs) / 1000
            val samples = ShortArray(count)
            val stepSamples = (sampleRate * 85) / 1000

            for (n in chord.indices) {
                val startIdx = n * stepSamples
                val freq = chord[n]
                for (i in startIdx until count) {
                    val t = (i - startIdx).toDouble() / sampleRate
                    val env = exp(-t * 5.2) * (1.0 - exp(-t * 90.0))
                    val wave = (sin(2.0 * PI * freq * t) + 0.25 * sin(4.0 * PI * freq * t)) * env * 0.20
                    val mixed = (samples[i] / 32767.0 + wave).coerceIn(-0.95, 0.95)
                    samples[i] = (mixed * 32767.0).toInt().toShort()
                }
            }
            writePcm(samples)
        }
    }

    private fun playTone(
        startFreq: Double,
        endFreq: Double,
        durationMs: Int,
        volume: Double,
        decay: Double
    ) {
        val count = (sampleRate * durationMs) / 1000
        val samples = ShortArray(count)
        var phase = 0.0
        for (i in 0 until count) {
            val u = i.toDouble() / count
            val t = i.toDouble() / sampleRate
            val freq = startFreq + (endFreq - startFreq) * u
            phase += 2.0 * PI * freq / sampleRate
            val attack = (1.0 - exp(-t * 140.0))
            val env = exp(-t * decay) * attack
            val tone = (sin(phase) + 0.18 * sin(phase * 2.0)) * env * volume
            samples[i] = (tone.coerceIn(-0.95, 0.95) * 32767.0).toInt().toShort()
        }
        writePcm(samples)
    }

    private fun writePcm(samples: ShortArray) {
        var track: AudioTrack? = null
        try {
            val byteCount = samples.size * 2
            val minBuf = AudioTrack.getMinBufferSize(
                sampleRate,
                AudioFormat.CHANNEL_OUT_MONO,
                AudioFormat.ENCODING_PCM_16BIT
            ).coerceAtLeast(byteCount)

            track = AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_GAME)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build()
                )
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setSampleRate(sampleRate)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                        .build()
                )
                .setBufferSizeInBytes(minBuf)
                .setTransferMode(AudioTrack.MODE_STATIC)
                .build()

            track.write(samples, 0, samples.size)
            track.play()
            Thread.sleep((samples.size * 1000L) / sampleRate + 35L)
        } catch (_: Throwable) {
            // Silently ignore audio device unavailability (e.g. headless test environments)
        } finally {
            try {
                track?.stop()
                track?.release()
            } catch (_: Throwable) {
                // Ignore cleanup error
            }
        }
    }
}
