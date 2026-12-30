package com.example.data.runtime

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.UnknownHostException

class RuntimeInputBudgetTest {

    @Test
    fun wandboxDnsFailureIsReportedAsOfflineWithSupportedFallbacks() {
        val message = cloudSandboxOfflineMessage(
            UnknownHostException("Unable to resolve host \"wandbox.org\": No address associated with hostname")
        )

        assertTrue(message.orEmpty().contains("internet/DNS is offline"))
        assertTrue(message.orEmpty().contains("Node.js"))
        assertTrue(message.orEmpty().contains("Python-Lite"))
    }

    @Test
    fun compilerErrorsAreNotMisclassifiedAsOffline() {
        assertEquals(null, cloudSandboxOfflineMessage(IllegalStateException("compiler rejected source")))
    }

    @Test
    fun sandboxBridgeAcceptsPayloadAtLimit() {
        val raw = "x".repeat(MAX_SANDBOX_BRIDGE_RESULT_CHARS)

        assertEquals(raw, boundSandboxBridgeResult(raw))
    }

    @Test
    fun sandboxBridgeRejectsOversizedPayloadBeforeJsonParsing() {
        val raw = "x".repeat(MAX_SANDBOX_BRIDGE_RESULT_CHARS + 1)

        val bounded = boundSandboxBridgeResult(raw)

        assertEquals(
            """{"ok":false,"stdout":"","stderr":"Sandbox result exceeds the 64 KiB bridge response limit.","ms":0}""",
            bounded
        )
        assertTrue(bounded.length < MAX_SANDBOX_BRIDGE_RESULT_CHARS)
        assertFalse(bounded.contains(raw.take(128)))
    }

    @Test
    fun luaRejectsOversizedSourceWithoutTokenizingIt() {
        val result = LocalLuaInterpreter.execute("x".repeat(64 * 1024 + 1))

        assertFalse(result.ok)
        assertTrue(result.stderr.contains("64 KiB"))
    }

    @Test
    fun pythonRejectsOversizedSourceBeforeSplittingLines() {
        val result = LocalPythonInterpreter.execute("x".repeat(64 * 1024 + 1))

        assertFalse(result.ok)
        assertTrue(result.stderr.contains("64 KiB"))
    }

    @Test
    fun watRejectsOversizedInput() {
        val result = WatAssembler.assemble(" ".repeat(128 * 1024 + 1))

        assertTrue(result.isFailure)
        assertTrue(result.exceptionOrNull()?.message.orEmpty().contains("128 KiB"))
    }

    @Test
    fun watRejectsExcessiveTokenCount() {
        val source = "(module " + "x ".repeat(16_385) + ")"

        val result = WatAssembler.assemble(source)

        assertTrue(result.isFailure)
        assertTrue(result.exceptionOrNull()?.message.orEmpty().contains("token safety limit"))
    }

    @Test
    fun watRejectsFunctionCountAboveSafetyLimit() {
        val source = "(module " + "(func) ".repeat(257) + ")"

        val result = WatAssembler.assemble(source)

        assertTrue(result.isFailure)
        assertTrue(result.exceptionOrNull()?.message.orEmpty().contains("function safety limit"))
    }

    @Test
    fun watRejectsTrailingTokensAfterModule() {
        val result = WatAssembler.assemble("(module (func)) trailing")

        assertTrue(result.isFailure)
        assertTrue(result.exceptionOrNull()?.message.orEmpty().contains("trailing tokens"))
    }

    @Test
    fun watRejectsExcessiveNestingBeforeRecursiveParsingOverflowsStack() {
        val source = "(module " + "(".repeat(140) + "func" + ")".repeat(140) + ")"

        val result = WatAssembler.assemble(source)

        assertTrue(result.isFailure)
        assertTrue(result.exceptionOrNull()?.message.orEmpty().contains("nesting safety limit"))
    }
}
