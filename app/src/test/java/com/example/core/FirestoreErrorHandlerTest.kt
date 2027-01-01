package com.example.core

import kotlinx.coroutines.CancellationException
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class FirestoreErrorHandlerTest {


    @Test
    fun causeTraversalFindsMatchingCauseAndStopsAtCycle() {
        val first = IllegalStateException("outer")
        val second = IllegalArgumentException("inner")
        first.initCause(second)
        second.initCause(first)

        assertSame(second, findInCauseChain(first) { it is IllegalArgumentException })
        assertNull(findInCauseChain(first) { it is SecurityException })
    }

    @Test
    fun causeTraversalHonorsDepthLimit() {
        val root = IllegalStateException("root")
        var current: Throwable = root
        repeat(40) { index ->
            val next = IllegalArgumentException("cause-$index")
            current.initCause(next)
            current = next
        }

        assertNull(findInCauseChain(root, maxDepth = 16) { it === current })
    }


    @Test
    fun firestoreErrorHandlerRethrowsWrappedCoroutineCancellation() {
        val cancellation = CancellationException("sync cancelled")
        val wrapped = IllegalStateException("stream wrapper", cancellation)

        val thrown = assertThrows(CancellationException::class.java) {
            handleFirestoreError(wrapped, OperationType.LIST, "private/path")
        }

        assertSame(cancellation, thrown)
    }

    @Test
    fun diagnosticSummaryContainsOnlySafeErrorCategoryAndOperation() {
        val summary = safeFirestoreDiagnosticSummary(
            errorCode = "PERMISSION_DENIED",
            operationType = OperationType.WRITE
        )

        assertTrue(summary.contains("PERMISSION_DENIED"))
        assertTrue(summary.contains("operationType=write"))
        assertFalse(summary.contains("user@example.com"))
        assertFalse(summary.contains("users/alice"))
        assertFalse(summary.contains("private-token"))
    }
}
