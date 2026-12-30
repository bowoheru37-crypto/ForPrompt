package com.example.data.io

import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

/**
 * Streams at most [maxBytes] without buffering the complete payload.
 *
 * A one-byte look-ahead rejects an oversized stream when [rejectOversize] is true.
 * Prefix callers can set it to false to stop exactly at the byte budget.
 * Zero-length bulk reads fall back to one-byte reads to guarantee forward progress.
 * [checkActive] lets coroutine callers cancel between blocking reads.
 */
internal fun copyBoundedStreamBlocking(
    input: InputStream,
    output: OutputStream,
    maxBytes: Long,
    limitErrorMessage: String = "Input exceeds $maxBytes byte limit.",
    rejectOversize: Boolean = true,
    checkActive: () -> Unit = {}
): Long {
    require(maxBytes in 0 until Long.MAX_VALUE) { "Invalid byte limit." }

    val buffer = ByteArray(8 * 1024)
    var copied = 0L
    while (true) {
        checkActive()
        val remaining = maxBytes - copied
        if (remaining == 0L && !rejectOversize) break
        val readLimit = if (rejectOversize) remaining + 1L else remaining
        val requested = minOf(buffer.size.toLong(), readLimit).coerceAtLeast(1L).toInt()
        val read = input.read(buffer, 0, requested)

        when {
            read < 0 -> break
            read == 0 -> {
                val single = input.read()
                if (single < 0) break
                if (remaining == 0L) throw IOException(limitErrorMessage)
                output.write(single)
                copied++
            }
            read.toLong() > remaining -> throw IOException(limitErrorMessage)
            else -> {
                output.write(buffer, 0, read)
                copied += read
            }
        }
    }
    return copied
}

/** Reads a bounded stream into memory; use [copyBoundedStreamBlocking] for larger payloads. */
internal fun readBoundedBytesBlocking(
    input: InputStream,
    maxBytes: Int,
    limitErrorMessage: String = "Input exceeds $maxBytes byte limit.",
    rejectOversize: Boolean = true,
    checkActive: () -> Unit = {}
): ByteArray {
    require(maxBytes in 0 until Int.MAX_VALUE) { "Invalid byte limit." }
    val output = ByteArrayOutputStream(minOf(maxBytes, 32 * 1024))
    copyBoundedStreamBlocking(
        input = input,
        output = output,
        maxBytes = maxBytes.toLong(),
        limitErrorMessage = limitErrorMessage,
        rejectOversize = rejectOversize,
        checkActive = checkActive
    )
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
