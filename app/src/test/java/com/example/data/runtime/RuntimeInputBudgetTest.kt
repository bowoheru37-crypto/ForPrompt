package com.example.data.runtime

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RuntimeInputBudgetTest {


    @Test
    fun sandboxBridgeAcceptsPayloadAtLimit() {
        val raw = "x".repeat(MAX_SANDBOX_BRIDGE_RESULT_CHARS)

        assertEquals(raw, boundSandboxBridgeResult(raw))
    }

    @Test
    fun sandboxBridgeRejectsOversizedPayloadBeforeJsonParsing() {
        val raw = "x".repeat(MAX_SANDBOX_BRIDGE_RESULT_CHARS + 1)

        val bounded = boundSandboxBridgeResult(raw)
        val result = JSONObject(bounded)

        assertTrue(bounded.length < MAX_SANDBOX_BRIDGE_RESULT_CHARS)
        assertFalse(result.getBoolean("ok"))
        assertEquals("", result.getString("stdout"))
        assertTrue(result.getString("stderr").contains("64 KiB"))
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
