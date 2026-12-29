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
        val safeNotes = notesHz.take(MAX_MELODY_NOTES)
        if (safeNotes.isEmpty()) return@withContext
        val sampleRate = 22050
        val pcm = synthesizePcm(safeNotes, bpm, sampleRate)
        val totalSamples = pcm.size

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
                .setBufferSizeInBytes(maxOf(minBuf, pcm.size * 2))
                .setTransferMode(AudioTrack.MODE_STATIC)
                .build()
        } catch (_: Exception) {
            return@withContext
        }

        if (track.state != AudioTrack.STATE_INITIALIZED) {
            runCatching { track.release() }
            return@withContext
        }

        synchronized(this@AudioEngine) {
            synthTrack = track
        }
        try {
            track.write(pcm, 0, pcm.size)
            track.play()

            val durationMs = ((totalSamples.toDouble() / sampleRate) * 1000).toLong() + 120L
            var elapsed = 0L
            while (isActive && elapsed < durationMs) {
                kotlinx.coroutines.delay(50)
                elapsed += 50
            }
        } finally {
            stopMelody()
        }
    }

    @Synchronized
    fun stopMelody() {
        val track = synthTrack
        synthTrack = null
        if (track != null) {
            try {
                if (track.playState == AudioTrack.PLAYSTATE_PLAYING) {
                    track.stop()
                }
            } catch (_: Exception) {
            }
            try {
                track.release()
            } catch (_: Exception) {
            }
        }
    }

    private fun synthesizePcm(notesHz: List<Double>, bpm: Int, sampleRate: Int = 22050): ShortArray {
        val safeNotes = notesHz.take(MAX_MELODY_NOTES)
        val beatSec = (60.0 / bpm.coerceIn(60, 180)) * 0.5
        val noteSamples = (sampleRate * beatSec).toInt().coerceAtLeast(1000)
        val totalSamples = noteSamples * safeNotes.size
        val pcm = ShortArray(totalSamples)
        safeNotes.forEachIndexed { idx, freq ->
            val safeFreq = freq.coerceIn(130.0, 1047.0)
            val start = idx * noteSamples
            for (i in 0 until noteSamples) {
                val t = i.toDouble() / sampleRate
                val attack = (i.toDouble() / (noteSamples * 0.08)).coerceAtMost(1.0)
                val release = ((noteSamples - i).toDouble() / (noteSamples * 0.25)).coerceAtMost(1.0)
                val env = (attack * release).coerceIn(0.0, 1.0)
                val fundamental = sin(2.0 * PI * safeFreq * t)
                val harmonic = 0.25 * sin(4.0 * PI * safeFreq * t)
                val sample = (fundamental + harmonic) * env * 0.45
                pcm[start + i] = (sample * Short.MAX_VALUE).toInt().toShort()
            }
        }
        return pcm
    }

    suspend fun renderMelodyToWav(
        notesHz: List<Double>,
        bpm: Int,
        outputStream: OutputStream
    ) = withContext(Dispatchers.IO) {
        val safeNotes = notesHz.take(MAX_MELODY_NOTES)
        if (safeNotes.isEmpty()) return@withContext
        val sampleRate = 22050
        val pcm = synthesizePcm(safeNotes, bpm, sampleRate)
        val dataSize = pcm.size * 2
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
        val pcmBytes = ByteBuffer.allocate(dataSize).order(ByteOrder.LITTLE_ENDIAN)
        pcm.forEach { pcmBytes.putShort(it) }
        outputStream.write(pcmBytes.array())
        outputStream.flush()
    }

    @Synchronized
    fun release() {
        pendingUtterance = null
        stopMelody()
        tts?.stop()
        tts?.shutdown()
        tts = null
    }

    companion object {
        private const val MAX_MELODY_NOTES = 64
    }
}
