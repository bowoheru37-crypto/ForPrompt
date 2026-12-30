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

/**
 * Resolves a failed Result with a fallback without swallowing coroutine cancellation.
 *
 * Kotlin's standard getOrElse treats CancellationException like any other Throwable,
 * which can turn a cancelled network operation into a normal fallback value.
 */
internal inline fun <T> Result<T>.getOrElsePreservingCancellation(
    onFailure: (Throwable) -> T
): T = fold(
    onSuccess = { it },
    onFailure = { error ->
        if (error is CancellationException) throw error
        onFailure(error)
    }
)
