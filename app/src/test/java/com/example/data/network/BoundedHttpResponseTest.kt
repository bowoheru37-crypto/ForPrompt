package com.example.data.network

import java.io.ByteArrayInputStream
import java.io.IOException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class BoundedHttpResponseTest {

    @Test
    fun readsUtf8BodyWithinLimit() {
        val text = "mobile-safe-response"
        val result = readUtf8Bounded(ByteArrayInputStream(text.toByteArray(Charsets.UTF_8)), 64)

        assertEquals(text, result)
    }

    @Test
    fun acceptsBodyExactlyAtByteLimit() {
        val bytes = "abcd".toByteArray(Charsets.UTF_8)

        assertEquals("abcd", readUtf8Bounded(ByteArrayInputStream(bytes), bytes.size))
    }


    @Test
    fun recoversFromTransientZeroLengthBulkRead() {
        val source = "bounded-http".toByteArray(Charsets.UTF_8)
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

        assertEquals("bounded-http", readUtf8Bounded(input, source.size))
    }

    @Test
    fun rejectsBodyThatExceedsByteLimit() {
        assertThrows(IOException::class.java) {
            readUtf8Bounded(ByteArrayInputStream("abcde".toByteArray(Charsets.UTF_8)), 4)
        }
    }
}
