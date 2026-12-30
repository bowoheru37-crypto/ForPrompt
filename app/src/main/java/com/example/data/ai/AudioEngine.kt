package com.example.data.ai

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.speech.tts.TextToSpeech
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import java.io.OutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.Locale
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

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
    private var melodyGeneration = 0L
    @Volatile
    private var pendingUtterance: Triple<String, Float, Float>? = null

    init {
        tts = TextToSpeech(context.applicationContext) { status ->
            if (status == TextToSpeech.SUCCESS) {
                tts?.language = Locale.getDefault()
                ttsReady = true
                pendingUtterance?.let { (txt, rate, pitch) ->
                    pendingUtterance = null
                    speak(txt, rate, pitch)
                }
            }
        }
    }

    fun speak(text: String, rate: Float = 1.0f, pitch: Float = 1.0f): Boolean {
        val engine = tts ?: return false
        val safeText = text.trim().take(3500)
        if (safeText.isEmpty()) return false
        if (!ttsReady) {
            pendingUtterance = Triple(safeText, rate, pitch)
            return false
        }
        engine.setSpeechRate(rate.coerceIn(0.5f, 2.0f))
        engine.setPitch(pitch.coerceIn(0.5f, 1.8f))
        engine.speak(safeText, TextToSpeech.QUEUE_FLUSH, null, "forge_tts_${System.currentTimeMillis()}")
        return true
    }

    fun stopSpeaking() {
        pendingUtterance = null
        tts?.stop()
    }

    suspend fun playMelody(notesHz: List<Double>, bpm: Int = 112) = withContext(Dispatchers.Default) {
        stopMelody()
        if (notesHz.isEmpty()) return@withContext
        val generation = melodyGeneration
        val sampleRate = 22050
        val pcm = PcmMelodySynthesizer.synthesize(notesHz, bpm, sampleRate)
        if (!isActive || generation != melodyGeneration) return@withContext

        val minBuf = AudioTrack.getMinBufferSize(
            sampleRate,
            AudioFormat.CHANNEL_OUT_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        )
        val track = AudioTrack.Builder()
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
            .setBufferSizeInBytes(maxOf(minBuf, pcm.size * 2))
            .setTransferMode(AudioTrack.MODE_STATIC)
            .build()

        if (!isActive || generation != melodyGeneration) {
            runCatching { track.release() }
            return@withContext
        }
        synthTrack = track
        try {
            check(generation == melodyGeneration) { "Melody playback was stopped." }
            check(track.state == AudioTrack.STATE_INITIALIZED) {
                "Audio output could not be initialized."
            }
            val written = track.write(pcm, 0, pcm.size)
            check(written == pcm.size) {
                "Audio output accepted only " + written + " of " + pcm.size + " samples."
            }
            track.play()

            val durationMs = ((pcm.size.toDouble() / sampleRate) * 1000).toLong() + 120L
            var elapsed = 0L
            while (isActive && generation == melodyGeneration && elapsed < durationMs) {
                kotlinx.coroutines.delay(50)
                elapsed += 50
            }
        } finally {
            if (synthTrack === track) {
                synthTrack = null
                releaseTrack(track)
            }
        }
    }

    fun stopMelody() {
        melodyGeneration += 1
        val track = synthTrack
        synthTrack = null
        if (track != null) releaseTrack(track)
    }

    private fun releaseTrack(track: AudioTrack) {
        try {
            if (track.playState == AudioTrack.PLAYSTATE_PLAYING) track.stop()
        } catch (_: Exception) {
        } finally {
            runCatching { track.release() }
        }
    }

    suspend fun renderMelodyToWav(
        notesHz: List<Double>,
        bpm: Int,
        outputStream: OutputStream
    ) {
        val sampleRate = 22050
        // Synthesis is CPU work; keep it off the IO dispatcher used for SAF writes.
        val pcm = withContext(Dispatchers.Default) {
            PcmMelodySynthesizer.synthesize(notesHz, bpm, sampleRate)
        }
        withContext(Dispatchers.IO) {
            val dataSize = Math.multiplyExact(pcm.size, 2)
            val header = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN).apply {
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
            outputStream.write(header)
            // Stream PCM in bounded chunks instead of allocating a second full-size audio buffer.
            val pcmBytes = ByteArray(16 * 1024)
            var sampleIndex = 0
            while (sampleIndex < pcm.size) {
                currentCoroutineContext().ensureActive()
                val sampleCount = minOf(pcmBytes.size / 2, pcm.size - sampleIndex)
                for (i in 0 until sampleCount) {
                    val sample = pcm[sampleIndex + i].toInt()
                    pcmBytes[i * 2] = sample.toByte()
                    pcmBytes[i * 2 + 1] = (sample shr 8).toByte()
                }
                outputStream.write(pcmBytes, 0, sampleCount * 2)
                sampleIndex += sampleCount
            }
            outputStream.flush()
        }
    }

    fun release() {
        pendingUtterance = null
        stopMelody()
        tts?.stop()
        tts?.shutdown()
        tts = null
    }
}

internal object PcmMelodySynthesizer {
    const val MAX_NOTES = 128
    private const val DEFAULT_SAMPLE_RATE = 22050

    fun synthesize(
        notesHz: List<Double>,
        bpm: Int,
        sampleRate: Int = DEFAULT_SAMPLE_RATE
    ): ShortArray {
        require(notesHz.size <= MAX_NOTES) {
            "Melody exceeds the " + MAX_NOTES + " note mobile safety limit."
        }
        require(sampleRate in 8_000..48_000) { "Unsupported audio sample rate." }
        require(notesHz.all { it.isFinite() && it > 0.0 }) {
            "Melody frequencies must be finite positive values."
        }

        val beatSec = (60.0 / bpm.coerceIn(60, 180)) * 0.5
        val noteSamples = (sampleRate * beatSec).toInt().coerceAtLeast(1000)
        val totalSamples = Math.multiplyExact(noteSamples, notesHz.size)
        val pcm = ShortArray(totalSamples)
        notesHz.forEachIndexed { idx, freq ->
            val safeFreq = freq.coerceIn(130.0, 1047.0)
            val start = idx * noteSamples
            val phaseStep = 2.0 * PI * safeFreq / sampleRate
            val stepSin = sin(phaseStep)
            val stepCos = cos(phaseStep)
            var sinPhase = 0.0
            var cosPhase = 1.0
            for (i in 0 until noteSamples) {
                val attack = (i.toDouble() / (noteSamples * 0.08)).coerceAtMost(1.0)
                val release = ((noteSamples - i).toDouble() / (noteSamples * 0.25)).coerceAtMost(1.0)
                val env = (attack * release).coerceIn(0.0, 1.0)
                val fundamental = sinPhase
                // sin(2θ) = 2 sin(θ) cos(θ), avoiding per-sample trigonometric calls.
                val harmonic = 0.25 * (2.0 * sinPhase * cosPhase)
                val sample = (fundamental + harmonic) * env * 0.45
                pcm[start + i] = (sample * Short.MAX_VALUE).toInt().toShort()

                val nextSin = sinPhase * stepCos + cosPhase * stepSin
                val nextCos = cosPhase * stepCos - sinPhase * stepSin
                sinPhase = nextSin
                cosPhase = nextCos
                // Correct small floating-point drift occasionally without paying per-sample sqrt.
                if ((i and 1023) == 1023) {
                    val magnitude = sqrt(sinPhase * sinPhase + cosPhase * cosPhase)
                    if (magnitude > 0.0) {
                        sinPhase /= magnitude
                        cosPhase /= magnitude
                    }
                }
            }
        }
        return pcm
    }
}
