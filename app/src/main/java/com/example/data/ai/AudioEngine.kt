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
            engine.speak(safeText, TextToSpeech.QUEUE_FLUSH, null, "forge_tts_${System.currentTimeMillis()}") == TextToSpeech.SUCCESS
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
        val generation = melodyGeneration
        val pcmBytes = synthesizePcmBytes(safeNotes, bpm)
        if (!isActive || generation != melodyGeneration || pcmBytes.isEmpty()) return@withContext

        val minBuf = AudioTrack.getMinBufferSize(DEFAULT_SAMPLE_RATE, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT)
        check(minBuf > 0) { "Audio output is unavailable on this device." }
        val track = AudioTrack.Builder()
            .setAudioAttributes(
                AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build()
            )
            .setAudioFormat(
                AudioFormat.Builder().setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .setSampleRate(DEFAULT_SAMPLE_RATE).setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build()
            )
            .setBufferSizeInBytes(maxOf(minBuf, pcmBytes.size))
            .setTransferMode(AudioTrack.MODE_STATIC)
            .build()

        val accepted = synchronized(this@AudioEngine) {
            if (!isActive || generation != melodyGeneration) false
            else { synthTrack = track; true }
        }
        if (!accepted) {
            runCatching { track.release() }
            return@withContext
        }
        try {
            check(track.state == AudioTrack.STATE_INITIALIZED) { "Audio output could not be initialized." }
            val written = track.write(pcmBytes, 0, pcmBytes.size)
            check(written == pcmBytes.size) { "Audio output accepted only $written of ${pcmBytes.size} bytes." }
            check(generation == melodyGeneration) { "Melody playback was stopped." }
            track.play()
            val durationMs = ((pcmBytes.size / 2.0 / DEFAULT_SAMPLE_RATE) * 1000).toLong() + 120L
            var elapsed = 0L
            while (isActive && generation == melodyGeneration && elapsed < durationMs) {
                kotlinx.coroutines.delay(50)
                elapsed += 50
            }
        } finally {
            stopMelodyIfCurrent(track)
        }
    }

    private fun stopMelodyIfCurrent(expected: AudioTrack) {
        val release = synchronized(this@AudioEngine) {
            if (synthTrack === expected) {
                synthTrack = null
                melodyGeneration += 1
                true
            } else false
        }
        if (release) releaseTrack(expected)
    }
    @Synchronized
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

    suspend fun renderMelodyToWav(notesHz: List<Double>, bpm: Int, outputStream: OutputStream) {
        val safeNotes = filterFiniteNotes(notesHz)
        require(safeNotes.isNotEmpty()) { "Melody has no valid finite positive notes." }
        val pcmBytes = withContext(Dispatchers.Default) { synthesizePcmBytes(safeNotes, bpm) }
        withContext(Dispatchers.IO) {
            outputStream.write(buildWavHeader(pcmBytes.size, DEFAULT_SAMPLE_RATE))
            val chunkSize = 16 * 1024
            var offset = 0
            while (offset < pcmBytes.size) {
                currentCoroutineContext().ensureActive()
                val count = minOf(chunkSize, pcmBytes.size - offset)
                outputStream.write(pcmBytes, offset, count)
                offset += count
            }
            outputStream.flush()
        }
    }

    companion object {
        private const val DEFAULT_SAMPLE_RATE = 22_050
        private const val MAX_AUDIO_INPUT_SCAN = 256

        internal fun filterFiniteNotes(notesHz: List<Double>): List<Double> =
            PcmMelodySynthesizer.filterFiniteNotes(notesHz)

        internal fun synthesizePcmBytes(notesHz: List<Double>, bpm: Int, sampleRate: Int = DEFAULT_SAMPLE_RATE): ByteArray =
            PcmMelodySynthesizer.synthesizeBytes(notesHz, bpm, sampleRate)

        internal fun buildWavHeader(dataSizeBytes: Int, sampleRate: Int = DEFAULT_SAMPLE_RATE): ByteArray =
            PcmMelodySynthesizer.buildWavHeader(dataSizeBytes, sampleRate)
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
}

internal object PcmMelodySynthesizer {
    const val MAX_NOTES = 64
    const val MAX_TOTAL_SAMPLES = 2_000_000
    private const val MAX_INPUT_SCAN = 256
    private const val DEFAULT_SAMPLE_RATE = 22050

    fun filterFiniteNotes(notesHz: List<Double>): List<Double> =
        notesHz.asSequence()
            .take(MAX_INPUT_SCAN)
            .filter { it.isFinite() && it > 0.0 }
            .take(MAX_NOTES)
            .toList()

    fun buildWavHeader(dataSizeBytes: Int, sampleRate: Int = DEFAULT_SAMPLE_RATE): ByteArray {
        require(dataSizeBytes >= 0 && dataSizeBytes <= Int.MAX_VALUE - 36) {
            "WAV data size exceeds the RIFF format limit."
        }
        require(sampleRate in 8_000..48_000) { "Unsupported WAV sample rate." }
        return ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN).apply {
            put("RIFF".toByteArray(Charsets.US_ASCII))
            putInt(36 + dataSizeBytes)
            put("WAVE".toByteArray(Charsets.US_ASCII))
            put("fmt ".toByteArray(Charsets.US_ASCII))
            putInt(16)
            putShort(1)
            putShort(1)
            putInt(sampleRate)
            putInt(sampleRate * 2)
            putShort(2)
            putShort(16)
            put("data".toByteArray(Charsets.US_ASCII))
            putInt(dataSizeBytes)
        }.array()
    }

    fun synthesizeBytes(notesHz: List<Double>, bpm: Int, sampleRate: Int = DEFAULT_SAMPLE_RATE): ByteArray {
        require(sampleRate in 8_000..48_000) { "Unsupported audio sample rate." }
        if (notesHz.isEmpty()) return ByteArray(0)
        require(notesHz.size <= MAX_NOTES) { "Melody must contain at most $MAX_NOTES notes." }
        require(notesHz.all { it.isFinite() && it > 0.0 }) { "Melody frequencies must be finite positive values." }
        val beatSec = (60.0 / bpm.coerceIn(60, 180)) * 0.5
        val noteSamples = (sampleRate * beatSec).toInt().coerceAtLeast(1_000)
        val totalSamples = Math.multiplyExact(noteSamples, notesHz.size)
        require(totalSamples <= MAX_TOTAL_SAMPLES) { "Melody exceeds the $MAX_TOTAL_SAMPLES sample budget." }
        val pcm = ByteArray(Math.multiplyExact(totalSamples, 2))
        notesHz.forEachIndexed { noteIndex, frequency ->
            val safeFreq = frequency.coerceIn(130.0, 1_047.0)
            val startSample = noteIndex * noteSamples
            val phaseStep = 2.0 * PI * safeFreq / sampleRate
            val stepSin = sin(phaseStep)
            val stepCos = cos(phaseStep)
            var sinPhase = 0.0
            var cosPhase = 1.0
            for (i in 0 until noteSamples) {
                val attack = (i.toDouble() / (noteSamples * 0.08)).coerceAtMost(1.0)
                val release = ((noteSamples - i).toDouble() / (noteSamples * 0.25)).coerceAtMost(1.0)
                val envelope = (attack * release).coerceIn(0.0, 1.0)
                val sample = ((sinPhase + 0.25 * (2.0 * sinPhase * cosPhase)) * envelope * 0.45 *
                    Short.MAX_VALUE).toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
                val index = (startSample + i) * 2
                pcm[index] = sample.toByte()
                pcm[index + 1] = (sample shr 8).toByte()
                val nextSin = sinPhase * stepCos + cosPhase * stepSin
                val nextCos = cosPhase * stepCos - sinPhase * stepSin
                sinPhase = nextSin
                cosPhase = nextCos
                if ((i and 1023) == 1023) {
                    val magnitude = sqrt(sinPhase * sinPhase + cosPhase * cosPhase)
                    if (magnitude > 0.0) { sinPhase /= magnitude; cosPhase /= magnitude }
                }
            }
        }
        return pcm
    }

    fun synthesize(notesHz: List<Double>, bpm: Int, sampleRate: Int = DEFAULT_SAMPLE_RATE): ShortArray {
        val bytes = synthesizeBytes(notesHz, bpm, sampleRate)
        return ShortArray(bytes.size / 2) { index ->
            ((bytes[index * 2 + 1].toInt() shl 8) or (bytes[index * 2].toInt() and 0xff)).toShort()
        }
    }

}
