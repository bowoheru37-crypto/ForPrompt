package com.example.core

import kotlinx.coroutines.CancellationException

/**
 * Converts ordinary failures to Result while preserving structured-concurrency cancellation.
 *
 * Never use kotlin.runCatching around a suspending operation unless cancellation is
 * explicitly rethrown: CancellationException is an Exception on the JVM.
 */
internal suspend fun <T> runCatchingPreservingCancellation(
    block: suspend () -> T
): Result<T> = try {
    Result.success(block())
} catch (cancelled: CancellationException) {
    throw cancelled
} catch (error: Exception) {
    Result.failure(error)
}
