package com.example.data.ai

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class PcmMelodySynthesizerTest {

    @Test
    fun synthesizesDeterministicBoundedPcmForValidNotes() {
        val notes = listOf(220.0, 440.0, 880.0)

        val first = PcmMelodySynthesizer.synthesize(notes, bpm = 112)
        val second = PcmMelodySynthesizer.synthesize(notes, bpm = 112)

        assertTrue(first.isNotEmpty())
        assertEquals(first.size, second.size)
        assertTrue(first.contentEquals(second))
    }

    @Test
    fun oscillatorProducesNonSilentPcmForAudibleNotes() {
        val pcm = PcmMelodySynthesizer.synthesize(listOf(440.0, 660.0), bpm = 112)

        assertTrue(pcm.any { it.toInt() != 0 })
    }

    @Test
    fun acceptsEmptyMelodyWithoutAllocatingSamples() {
        assertTrue(PcmMelodySynthesizer.synthesize(emptyList(), bpm = 112).isEmpty())
    }

    @Test
    fun rejectsMelodiesAboveLowMemoryNoteLimit() {
        val notes = List(PcmMelodySynthesizer.MAX_NOTES + 1) { 440.0 }

        assertThrows(IllegalArgumentException::class.java) {
            PcmMelodySynthesizer.synthesize(notes, bpm = 112)
        }
    }

    @Test
    fun rejectsNonFiniteOrNonPositiveFrequencies() {
        listOf(Double.NaN, Double.POSITIVE_INFINITY, 0.0, -440.0).forEach { frequency ->
            assertThrows(IllegalArgumentException::class.java) {
                PcmMelodySynthesizer.synthesize(listOf(frequency), bpm = 112)
            }
        }
    }

    @Test
    fun rejectsUnsupportedSampleRates() {
        assertThrows(IllegalArgumentException::class.java) {
            PcmMelodySynthesizer.synthesize(listOf(440.0), bpm = 112, sampleRate = 96_000)
        }
    }
}
