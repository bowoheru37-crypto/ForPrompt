package com.example.core

import android.util.Log
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException

enum class OperationType(val value: String) {
    CREATE("create"),
    UPDATE("update"),
    DELETE("delete"),
    LIST("list"),
    GET("get"),
    WRITE("write"),
}

/**
 * Records Firestore diagnostics without logging account identifiers, email addresses,
 * document paths, payloads, or provider metadata. These values may contain personal
 * data and are not required to diagnose operation class or backend error category.
 */
internal fun safeFirestoreDiagnosticSummary(
    errorCode: String,
    operationType: OperationType
): String {
    // Both fields are sourced from an enum/class name, so no user-controlled value
    // or JSON/Android runtime dependency is required for this diagnostic record.
    val safeCode = errorCode.filter { it.isLetterOrDigit() || it == '_' }.take(80)
        .ifBlank { "UnknownError" }
    return "errorCode=$safeCode;operationType=${operationType.value}"
}

fun handleFirestoreError(
    exception: Throwable,
    operationType: OperationType,
    @Suppress("UNUSED_PARAMETER") path: String?
): String {
    val rootError = generateSequence(exception) { it.cause }
        .firstOrNull { it is FirebaseFirestoreException }
        ?: generateSequence(exception) { it.cause }
            .firstOrNull { it !is CancellationException }
        ?: exception

    val errorCode = (rootError as? FirebaseFirestoreException)?.code?.name
        ?: rootError.javaClass.simpleName.take(80).ifBlank { "UnknownError" }
    val safeSummary = safeFirestoreDiagnosticSummary(errorCode, operationType)

    Log.w("FirestoreError", "Firestore operation failed: $safeSummary")
    return safeSummary
}
