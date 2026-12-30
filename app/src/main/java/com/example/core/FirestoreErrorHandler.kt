package com.example.core

import android.util.Log
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import org.json.JSONObject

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
): String = JSONObject().apply {
    put("errorCode", errorCode)
    put("operationType", operationType.value)
}.toString()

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
