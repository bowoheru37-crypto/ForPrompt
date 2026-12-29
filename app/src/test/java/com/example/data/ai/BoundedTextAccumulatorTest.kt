package com.example.data.ai

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class BoundedTextAccumulatorTest {

    @Test
    fun publishesSnapshotsInBatchesAndAlwaysPublishesFinalPartialBatch() {
        val snapshots = mutableListOf<String>()
        val accumulator = BoundedTextAccumulator(
            maxChars = 32,
            snapshotIntervalChars = 5,
            onSnapshot = snapshots::add
        )

        accumulator.append("hel")
        accumulator.append("lo ")
        accumulator.append("world")

        assertEquals("hello world", accumulator.finish())
        assertEquals(listOf("hello ", "hello world"), snapshots)
    }

    @Test
    fun rejectsOutputThatWouldExceedConfiguredLimitWithoutAppendingPartialChunk() {
        val accumulator = BoundedTextAccumulator(
            maxChars = 5,
            snapshotIntervalChars = 2
        )
        accumulator.append("1234")

        assertThrows(StreamOutputLimitExceededException::class.java) {
            accumulator.append("567")
        }
        assertEquals("1234", accumulator.finish())
    }

    @Test
    fun acceptsOutputExactlyAtConfiguredLimit() {
        val accumulator = BoundedTextAccumulator(
            maxChars = 4,
            snapshotIntervalChars = 8
        )

        accumulator.append("ab")
        accumulator.append("cd")

        assertEquals("abcd", accumulator.finish())
    }

    @Test
    fun rejectsInvalidLimitsAtConstruction() {
        assertThrows(IllegalArgumentException::class.java) {
            BoundedTextAccumulator(maxChars = 0, snapshotIntervalChars = 1)
        }
        assertThrows(IllegalArgumentException::class.java) {
            BoundedTextAccumulator(maxChars = 1, snapshotIntervalChars = 0)
        }
    }
}
