package com.example.core

import android.util.Log
import com.google.firebase.firestore.FirebaseFirestoreException
import java.util.Collections
import java.util.IdentityHashMap
import kotlinx.coroutines.CancellationException

enum class OperationType(val value: String) {
    CREATE("create"),
    UPDATE("update"),
    DELETE("delete"),
    LIST("list"),
    GET("get"),
    WRITE("write"),
}


private const val MAX_CAUSE_CHAIN_DEPTH = 32

/**
 * Finds the first matching cause without trusting arbitrary Throwable cause graphs.
 * Identity tracking prevents cycles; a depth cap bounds work on malformed chains.
 */
internal fun findInCauseChain(
    error: Throwable,
    maxDepth: Int = MAX_CAUSE_CHAIN_DEPTH,
    predicate: (Throwable) -> Boolean
): Throwable? {
    if (maxDepth <= 0) return null
    val visited = Collections.newSetFromMap(IdentityHashMap<Throwable, Boolean>())
    var current: Throwable? = error
    repeat(maxDepth) {
        val candidate = current ?: return null
        if (!visited.add(candidate)) return null
        if (predicate(candidate)) return candidate
        current = candidate.cause
    }
    return null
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
    findInCauseChain(exception) { it is CancellationException }?.let {
        throw it as CancellationException
    }
    val rootError = findInCauseChain(exception) { it is FirebaseFirestoreException }
        ?: exception

    val errorCode = (rootError as? FirebaseFirestoreException)?.code?.name
        ?: rootError.javaClass.simpleName.take(80).ifBlank { "UnknownError" }
    val safeSummary = safeFirestoreDiagnosticSummary(errorCode, operationType)

    Log.w("FirestoreError", "Firestore operation failed: $safeSummary")
    return safeSummary
}
