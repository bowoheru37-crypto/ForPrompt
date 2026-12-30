package com.example.core

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FirestoreErrorHandlerTest {

    @Test
    fun diagnosticSummaryContainsOnlySafeErrorCategoryAndOperation() {
        val summary = safeFirestoreDiagnosticSummary(
            errorCode = "PERMISSION_DENIED",
            operationType = OperationType.WRITE
        )

        assertTrue(summary.contains("PERMISSION_DENIED"))
        assertTrue(summary.contains("\"operationType\":\"write\""))
        assertFalse(summary.contains("user@example.com"))
        assertFalse(summary.contains("users/alice"))
        assertFalse(summary.contains("private-token"))
    }
}
