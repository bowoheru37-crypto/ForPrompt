package com.example.data.io

import java.io.ByteArrayOutputStream
import java.io.InputStream
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

/**
 * Reads at most [maxBytes] from a blocking stream, with cooperative cancellation checks.
 *
 * A one-byte look-ahead distinguishes an exact-limit stream from an oversized one without
 * ever retaining data beyond the configured budget. Some ContentResolver streams may
 * return zero for a bulk read, so a single-byte fallback guarantees forward progress.
 */
internal suspend fun readBoundedBytes(
    input: InputStream,
    maxBytes: Int,
    limitErrorMessage: String = "Input exceeds $maxBytes byte limit."
): ByteArray {
    require(maxBytes in 0 until Int.MAX_VALUE) { "Invalid byte limit." }

    val output = ByteArrayOutputStream(minOf(maxBytes, 32 * 1024))
    val buffer = ByteArray(8 * 1024)

    while (true) {
        currentCoroutineContext().ensureActive()
        val remaining = maxBytes - output.size()
        val requested = minOf(buffer.size, remaining + 1)
        val read = input.read(buffer, 0, requested)

        when {
            read < 0 -> break
            read == 0 -> {
                val single = input.read()
                if (single < 0) break
                if (remaining == 0) throw IllegalStateException(limitErrorMessage)
                output.write(single)
            }
            read > remaining -> throw IllegalStateException(limitErrorMessage)
            else -> output.write(buffer, 0, read)
        }
    }

    return output.toByteArray()
}
