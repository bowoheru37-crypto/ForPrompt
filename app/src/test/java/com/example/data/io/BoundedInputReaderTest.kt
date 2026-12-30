package com.example.data.io

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.IOException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class BoundedInputReaderTest {

    @Test
    fun readsExactlyWithinLimit() = runBlocking {
        val expected = ByteArray(16 * 1024) { (it % 127).toByte() }

        val actual = readBoundedBytes(ByteArrayInputStream(expected), expected.size)

        assertArrayEquals(expected, actual)
    }

    @Test
    fun rejectsFirstByteBeyondLimitWithoutReturningOversizedBuffer() {
        val error = assertThrows(IOException::class.java) {
            runBlocking {
                readBoundedBytes(
                    ByteArrayInputStream(byteArrayOf(1, 2, 3, 4)),
                    maxBytes = 3,
                    limitErrorMessage = "limit exceeded"
                )
            }
        }

        assertEquals("limit exceeded", error.message)
    }

    @Test
    fun recoversFromZeroLengthBulkRead() = runBlocking {
        val source = byteArrayOf(4, 5, 6)
        val input = object : ByteArrayInputStream(source) {
            private var returnZero = true

            override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
                if (returnZero) {
                    returnZero = false
                    return 0
                }
                return super.read(buffer, offset, length)
            }
        }

        assertArrayEquals(source, readBoundedBytes(input, source.size))
    }


    @Test
    fun streamingCopyMakesProgressWhenBulkReadReturnsZero() {
        val source = byteArrayOf(10, 20, 30, 40)
        val input = object : ByteArrayInputStream(source) {
            private var returnZero = true

            override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
                if (returnZero) {
                    returnZero = false
                    return 0
                }
                return super.read(buffer, offset, length)
            }
        }
        val output = ByteArrayOutputStream()

        val copied = copyBoundedStreamBlocking(input, output, maxBytes = 4)

        assertEquals(4L, copied)
        assertArrayEquals(source, output.toByteArray())
    }

    @Test
    fun streamingCopyRejectsDataBeyondConfiguredBudget() {
        val output = ByteArrayOutputStream()

        val error = assertThrows(IOException::class.java) {
            copyBoundedStreamBlocking(
                ByteArrayInputStream(byteArrayOf(1, 2, 3, 4)),
                output,
                maxBytes = 3,
                limitErrorMessage = "archive limit"
            )
        }

        assertEquals("archive limit", error.message)
        assertArrayEquals(byteArrayOf(1, 2, 3), output.toByteArray())
    }

    @Test
    fun prefixReadStopsAtLimitWithoutConsumingMoreInput() {
        val input = ByteArrayInputStream(byteArrayOf(1, 2, 3, 4, 5))
        val output = ByteArrayOutputStream()

        val copied = copyBoundedStreamBlocking(
            input = input,
            output = output,
            maxBytes = 3,
            rejectOversize = false
        )

        assertEquals(3L, copied)
        assertArrayEquals(byteArrayOf(1, 2, 3), output.toByteArray())
        assertEquals(4, input.read())
    }

    @Test
    fun checksCoroutineCancellationBeforeReading() {
        val cancelledJob = Job().apply { cancel() }

        assertThrows(CancellationException::class.java) {
            runBlocking {
                withContext(cancelledJob) {
                    readBoundedBytes(ByteArrayInputStream(byteArrayOf(1)), 8)
                }
            }
        }
    }
}
