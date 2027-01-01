package com.example.data.ai

/**
 * Bounds accumulated model output and limits UI snapshot allocation to meaningful batches.
 *
 * A single final snapshot is emitted when the stream ends, even if the final batch is smaller
 * than [DEFAULT_SNAPSHOT_INTERVAL_CHARS]. Overflow is rejected rather than silently truncating
 * generated code or structured output.
 */
internal class BoundedTextAccumulator(
    private val maxChars: Int = DEFAULT_MAX_OUTPUT_CHARS,
    private val snapshotIntervalChars: Int = DEFAULT_SNAPSHOT_INTERVAL_CHARS,
    private val onSnapshot: ((String) -> Unit)? = null
) {
    private val buffer = StringBuilder()
    private var lastPublishedLength = 0

    init {
        require(maxChars > 0) { "maxChars must be positive." }
        require(snapshotIntervalChars > 0) { "snapshotIntervalChars must be positive." }
    }

    fun append(chunk: String) {
        if (chunk.isEmpty()) return
        if (chunk.length > maxChars - buffer.length) {
            throw StreamOutputLimitExceededException(maxChars)
        }
        buffer.append(chunk)
        if (buffer.length - lastPublishedLength >= snapshotIntervalChars) {
            val snapshot = buffer.toString()
            onSnapshot?.invoke(snapshot)
            lastPublishedLength = buffer.length
        }
    }

    fun finish(): String {
        val result = buffer.toString()
        if (result.length != lastPublishedLength) {
            onSnapshot?.invoke(result)
            lastPublishedLength = result.length
        }
        return result
    }

    private companion object {
        const val DEFAULT_MAX_OUTPUT_CHARS = 256 * 1024
        const val DEFAULT_SNAPSHOT_INTERVAL_CHARS = 1024
    }
}

internal class StreamOutputLimitExceededException(maxChars: Int) :
    IllegalStateException("Generated response exceeds the $maxChars character safety limit.")
