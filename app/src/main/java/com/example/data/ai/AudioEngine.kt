package com.example.data.ai

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.speech.tts.TextToSpeech
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import java.io.OutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.Locale
import kotlin.math.PI
import kotlin.math.sin

/**
 * On-device audio engine providing:
 * 1. Expressive TextToSpeech playback with speed, pitch, and warmup queueing.
 * 2. Real PCM AudioTrack synthesizer for generated musical melodies.
 * 3. Standard RIFF WAV audio exporter for SAF downloads.
 */
class AudioEngine(context: Context) {
    private var tts: TextToSpeech? = null
    @Volatile
    private var ttsReady = false
    @Volatile
    private var synthTrack: AudioTrack? = null
    @Volatile
    private var pendingUtterance: Triple<String, Float, Float>? = null

    init {
        tts = runCatching {
            TextToSpeech(context.applicationContext) { status ->
                if (status == TextToSpeech.SUCCESS) {
                    val pending = synchronized(this@AudioEngine) {
                        val engine = tts ?: return@synchronized null
                        runCatching { engine.language = Locale.getDefault() }
                        ttsReady = true
                        val queued = pendingUtterance
                        pendingUtterance = null
                        queued
                    }
                    pending?.let { (txt, rate, pitch) -> speak(txt, rate, pitch) }
                }
            }
        }.getOrNull()
    }

    @Synchronized
    fun speak(text: String, rate: Float = 1.0f, pitch: Float = 1.0f): Boolean {
        val engine = tts ?: return false
        val safeText = text.trim().take(3500)
        if (safeText.isEmpty()) return false
        if (!ttsReady) {
            pendingUtterance = Triple(safeText, rate, pitch)
            return false
        }
        return runCatching {
            engine.setSpeechRate(rate.coerceIn(0.5f, 2.0f))
            engine.setPitch(pitch.coerceIn(0.5f, 1.8f))
            engine.speak(safeText, TextToSpeech.QUEUE_FLUSH, null, "forge_tts_${System.currentTimeMillis()}")
            true
        }.getOrDefault(false)
    }

    @Synchronized
    fun stopSpeaking() {
        pendingUtterance = null
        runCatching { tts?.stop() }
    }

    suspend fun playMelody(notesHz: List<Double>, bpm: Int = 112) = withContext(Dispatchers.Default) {
        stopMelody()
        val safeNotes = filterFiniteNotes(notesHz)
        if (safeNotes.isEmpty()) return@withContext
        val sampleRate = DEFAULT_SAMPLE_RATE
        val pcmBytes = synthesizePcmBytesForSafeNotes(safeNotes, bpm, sampleRate)
        if (pcmBytes.isEmpty()) return@withContext
        val totalSamples = pcmBytes.size / 2

        val minBuf = AudioTrack.getMinBufferSize(
            sampleRate,
            AudioFormat.CHANNEL_OUT_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        ).coerceAtLeast(sampleRate / 2)
        val track = try {
            AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                        .build()
                )
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setSampleRate(sampleRate)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                        .build()
                )
                .setBufferSizeInBytes(maxOf(minBuf, pcmBytes.size))
                .setTransferMode(AudioTrack.MODE_STATIC)
                .build()
        } catch (_: Exception) {
            return@withContext
        }

        if (track.state != AudioTrack.STATE_INITIALIZED) {
            runCatching { track.release() }
            return@withContext
        }

        val assigned = synchronized(this@AudioEngine) {
            if (!isActive) {
                false
            } else {
                synthTrack = track
                true
            }
        }
        if (!assigned) {
            runCatching { track.release() }
            return@withContext
        }
        try {
            val written = track.write(pcmBytes, 0, pcmBytes.size)
            if (written < 0) return@withContext
            track.play()

            val durationMs = ((totalSamples.toDouble() / sampleRate) * 1000).toLong() + 120L
            var elapsed = 0L
            while (isActive && elapsed < durationMs) {
                kotlinx.coroutines.delay(50)
                elapsed += 50
            }
        } finally {
            stopMelodyIfCurrent(track)
        }
    }

    @Synchronized
    private fun stopMelodyIfCurrent(expected: AudioTrack) {
        if (synthTrack === expected) {
            stopMelody()
        } else {
            runCatching { expected.release() }
        }
    }

    @Synchronized
    fun stopMelody() {
        val track = synthTrack
        synthTrack = null
        if (track != null) {
            runCatching {
                if (track.playState == AudioTrack.PLAYSTATE_PLAYING) {
                    track.stop()
                }
            }
            runCatching { track.release() }
        }
    }

    suspend fun renderMelodyToWav(
        notesHz: List<Double>,
        bpm: Int,
        outputStream: OutputStream
    ) = withContext(Dispatchers.IO) {
        val safeNotes = filterFiniteNotes(notesHz)
        if (safeNotes.isEmpty()) return@withContext
        val sampleRate = DEFAULT_SAMPLE_RATE
        val pcmBytes = synthesizePcmBytesForSafeNotes(safeNotes, bpm, sampleRate)
        if (pcmBytes.isEmpty()) return@withContext
        outputStream.write(buildWavHeader(pcmBytes.size, sampleRate))
        var offset = 0
        while (offset < pcmBytes.size && isActive) {
            val len = minOf(WAV_CHUNK_BYTES, pcmBytes.size - offset)
            outputStream.write(pcmBytes, offset, len)
            offset += len
        }
        if (isActive) {
            outputStream.flush()
        }
    }

    @Synchronized
    fun release() {
        pendingUtterance = null
        ttsReady = false
        stopMelody()
        runCatching { tts?.stop() }
        runCatching { tts?.shutdown() }
        tts = null
    }

    companion object {
        internal const val DEFAULT_SAMPLE_RATE = 22_050
        internal const val MAX_MELODY_NOTES = 64
        private const val MAX_TOTAL_SAMPLES = 2_000_000L
        private const val WAV_CHUNK_BYTES = 16_384
        private const val TWO_PI = 2.0 * PI

        internal fun filterFiniteNotes(notesHz: List<Double>): List<Double> =
            notesHz.asSequence().filter { it.isFinite() }.take(MAX_MELODY_NOTES).toList()

        internal fun synthesizePcmBytes(
            notesHz: List<Double>,
            bpm: Int,
            sampleRate: Int = DEFAULT_SAMPLE_RATE
        ): ByteArray = synthesizePcmBytesForSafeNotes(filterFiniteNotes(notesHz), bpm, sampleRate)

        private fun synthesizePcmBytesForSafeNotes(
            safeNotes: List<Double>,
            bpm: Int,
            sampleRate: Int
        ): ByteArray {
            if (safeNotes.isEmpty() || sampleRate <= 0) return ByteArray(0)
            val beatSec = (60.0 / bpm.coerceIn(60, 180)) * 0.5
            val noteSamples = (sampleRate * beatSec).toInt().coerceAtLeast(1000)
            val totalSamplesLong = noteSamples.toLong() * safeNotes.size
            if (totalSamplesLong <= 0L || totalSamplesLong > MAX_TOTAL_SAMPLES) return ByteArray(0)
            val totalSamples = totalSamplesLong.toInt()
            val out = ByteArray(totalSamples * 2)
            val invAttack = 1.0 / (noteSamples * 0.08).coerceAtLeast(1.0)
            val invRelease = 1.0 / (noteSamples * 0.25).coerceAtLeast(1.0)
            val twoPiOverSr = TWO_PI / sampleRate
            var byteIdx = 0

            for (freq in safeNotes) {
                val safeFreq = freq.coerceIn(130.0, 1047.0)
                val phaseInc = twoPiOverSr * safeFreq
                var phase = 0.0
                for (i in 0 until noteSamples) {
                    val attack = (i * invAttack).coerceAtMost(1.0)
                    val release = ((noteSamples - i) * invRelease).coerceAtMost(1.0)
                    val env = (attack * release).coerceIn(0.0, 1.0)
                    val fundamental = sin(phase)
                    val harmonic = 0.25 * sin(phase * 2.0)
                    val sample = ((fundamental + harmonic) * env * 0.45).coerceIn(-1.0, 1.0)
                    val pcmVal = (sample * Short.MAX_VALUE).toInt()
                    out[byteIdx++] = (pcmVal and 0xFF).toByte()
                    out[byteIdx++] = ((pcmVal ushr 8) and 0xFF).toByte()
                    phase += phaseInc
                    if (phase >= TWO_PI) phase -= TWO_PI
                }
            }
            return out
        }

        internal fun buildWavHeader(
            dataSize: Int,
            sampleRate: Int = DEFAULT_SAMPLE_RATE
        ): ByteArray {
            require(dataSize >= 0) { "WAV dataSize must be non-negative." }
            require(sampleRate > 0) { "WAV sampleRate must be positive." }
            return ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN).apply {
                put("RIFF".toByteArray(Charsets.US_ASCII))
                putInt(36 + dataSize)
                put("WAVE".toByteArray(Charsets.US_ASCII))
                put("fmt ".toByteArray(Charsets.US_ASCII))
                putInt(16) // PCM chunk size
                putShort(1) // PCM format
                putShort(1) // mono
                putInt(sampleRate)
                putInt(sampleRate * 2) // byte rate
                putShort(2) // block align
                putShort(16) // bits per sample
                put("data".toByteArray(Charsets.US_ASCII))
                putInt(dataSize)
            }.array()
        }
    }
}
