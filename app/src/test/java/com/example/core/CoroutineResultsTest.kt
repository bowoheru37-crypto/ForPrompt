package com.example.core

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CoroutineResultsTest {

    @Test
    fun returnsSuccessfulValueAsResult() = runBlocking {
        assertEquals(Result.success("complete"), runCatchingPreservingCancellation { "complete" })
    }

    @Test
    fun convertsOrdinaryExceptionToFailure() = runBlocking {
        val result = runCatchingPreservingCancellation<String> {
            throw IllegalStateException("expected failure")
        }

        assertTrue(result.isFailure)
        assertEquals("expected failure", result.exceptionOrNull()?.message)
    }

    @Test
    fun rethrowsCancellationInsteadOfConvertingItToFailure() = runBlocking {
        var cancellationObserved = false
        try {
            runCatchingPreservingCancellation<String> {
                throw CancellationException("cancelled by caller")
            }
        } catch (cancelled: CancellationException) {
            cancellationObserved = true
            assertEquals("cancelled by caller", cancelled.message)
        }

        assertTrue("CancellationException must propagate to the caller", cancellationObserved)
    }
}
