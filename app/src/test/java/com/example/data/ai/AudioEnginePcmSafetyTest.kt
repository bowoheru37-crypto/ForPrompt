package com.example.data.ai

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.assertThrows
import org.junit.Test

class AudioEnginePcmSafetyTest {
    @Test
    fun filtersNonFiniteAndBoundsTheInputNoteScan() {
        val filtered = PcmMelodySynthesizer.filterFiniteNotes(
            listOf(Double.NaN, Double.POSITIVE_INFINITY, -1.0, 440.0) + List(100) { 880.0 }
        )
        assertEquals(64, filtered.size)
        assertTrue(filtered.all { it.isFinite() && it > 0.0 })
    }

    @Test
    fun pcmAndWavOutputUseBoundedByteBuffers() {
        val pcm = PcmMelodySynthesizer.synthesizeBytes(listOf(440.0, 523.25, 659.25), 112)
        assertTrue(pcm.isNotEmpty())
        assertEquals(0, pcm.size % 2)
        val header = PcmMelodySynthesizer.buildWavHeader(pcm.size)
        assertEquals("RIFF", String(header.copyOfRange(0, 4), Charsets.US_ASCII))
        assertEquals("WAVE", String(header.copyOfRange(8, 12), Charsets.US_ASCII))
        assertEquals(44, header.size)
    }

    @Test
    fun emptyMelodyReturnsAnEmptyBufferWithoutAllocatingSamples() {
        assertTrue(PcmMelodySynthesizer.synthesizeBytes(emptyList(), 112).isEmpty())
    }

    @Test
    fun synthesizerRejectsUnboundedOrInvalidInput() {
        assertThrows(IllegalArgumentException::class.java) {
            PcmMelodySynthesizer.synthesizeBytes(List(65) { 440.0 }, 112)
        }
        assertThrows(IllegalArgumentException::class.java) {
            PcmMelodySynthesizer.synthesizeBytes(listOf(Double.NaN), 112)
        }
        assertThrows(IllegalArgumentException::class.java) {
            PcmMelodySynthesizer.buildWavHeader(-1)
        }
    }
}
