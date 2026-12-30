package com.example.data.io

import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

/**
 * Reads a bounded blocking stream and makes forward progress even when a bulk read returns zero.
 * [checkActive] lets coroutine callers cooperatively stop between blocking reads.
 */
internal fun readBoundedBytesBlocking(
    input: InputStream,
    maxBytes: Int,
    limitErrorMessage: String = "Input exceeds $maxBytes byte limit.",
    checkActive: () -> Unit = {}
): ByteArray {
    require(maxBytes in 0 until Int.MAX_VALUE) { "Invalid byte limit." }

    val output = ByteArrayOutputStream(minOf(maxBytes, 32 * 1024))
    val buffer = ByteArray(8 * 1024)

    while (true) {
        checkActive()
        val remaining = maxBytes - output.size()
        val requested = minOf(buffer.size, remaining + 1)
        val read = input.read(buffer, 0, requested)

        when {
            read < 0 -> break
            read == 0 -> {
                val single = input.read()
                if (single < 0) break
                if (remaining == 0) throw IOException(limitErrorMessage)
                output.write(single)
            }
            read > remaining -> throw IOException(limitErrorMessage)
            else -> output.write(buffer, 0, read)
        }
    }

    return output.toByteArray()
}

/** Reads at most [maxBytes] from a blocking stream and checks coroutine cancellation per chunk. */
internal suspend fun readBoundedBytes(
    input: InputStream,
    maxBytes: Int,
    limitErrorMessage: String = "Input exceeds $maxBytes byte limit."
): ByteArray {
    val coroutineContext = currentCoroutineContext()
    return readBoundedBytesBlocking(input, maxBytes, limitErrorMessage) {
        coroutineContext.ensureActive()
    }
}
