package com.example.data.runtime

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class InterpreterResourceSafetyTest {
    @Test
    fun luaConcatTokenizerPreservesArithmeticAndAdjacentNumericOperands() {
        val result = LocalLuaInterpreter.execute(
            """
            print(1 + 2)
            print(1..2)
            print(3.5.."x")
            """.trimIndent()
        )
        assertTrue(result.stderr, result.ok)
        val lines = result.stdout.lines()
        assertTrue(lines.firstOrNull() == "3" || lines.firstOrNull() == "3.0")
        assertEquals("12", lines.getOrNull(1))
        assertEquals("3.5x", lines.getOrNull(2))
    }

    @Test
    fun luaRejectsNonFiniteLoopBoundsAndOversizedStrings() {
        val loop = LocalLuaInterpreter.execute(
            """
            local bad = 0 / 0
            for i = 1, 5, bad do
                print(i)
            end
            """.trimIndent()
        )
        assertFalse(loop.ok)
        assertTrue(loop.stderr.contains("finite"))

        val repeated = LocalLuaInterpreter.execute(
            """
            local value = string.rep("abcdefghij", 400)
            local huge = value .. value .. value .. value .. value
            print(#huge)
            """.trimIndent()
        )
        assertFalse(repeated.ok)
        assertTrue(repeated.stderr.contains("exceeds"))
    }

    @Test
    fun pythonRaisesSpecificErrorsForZeroDivisionAndRangeStep() {
        listOf("10 / 0", "10 // 0", "10 % 0").forEach { expression ->
            val result = LocalPythonInterpreter.execute("print($expression)")
            assertFalse(result.ok)
            assertTrue(result.stderr.contains("ZeroDivisionError"))
        }
        val range = LocalPythonInterpreter.execute("print(range(0, 10, 0))")
        assertFalse(range.ok)
        assertTrue(range.stderr.contains("ValueError"))
    }

    @Test
    fun pythonBoundsPowerAndStringGrowth() {
        val power = LocalPythonInterpreter.execute("print(10 ** 10000)")
        assertFalse(power.ok)
        assertTrue(power.stderr.contains("OverflowError"))

        val repeated = LocalPythonInterpreter.execute(
            """
            value = "a" * 500
            for i in range(40):
                value = value + ("b" * 500)
            """.trimIndent()
        )
        assertFalse(repeated.ok)
        assertTrue(repeated.stderr.contains("MemoryError"))
    }

    @Test
    fun pythonCollectionRenderingAndFStringsStayWithinStringBudget() {
        val rendered = LocalPythonInterpreter.execute(
            """
            values = ["a" * 16000, "b" * 16000]
            print(values)
            """.trimIndent()
        )
        assertTrue(rendered.stderr, rendered.ok)
        assertTrue(rendered.stdout.isNotEmpty())
        assertTrue(rendered.stdout.length <= 32_000)

        val fString = LocalPythonInterpreter.execute(
            """
            value = "x" * 16000
            message = f"prefix {value} suffix {value}"
            print(message)
            """.trimIndent()
        )
        assertFalse(fString.ok)
        assertTrue(fString.stderr.contains("f-string exceeds"))
    }

    @Test
    fun pythonRejectsOversizedListAndDictionaryLiterals() {
        val values = (1..5_001).joinToString(",")
        val list = LocalPythonInterpreter.execute("items = [$values]")
        assertFalse(list.ok)
        assertTrue(list.stderr.contains("list literal exceeds"))

        val pairs = (1..5_001).joinToString(",") { "'k':$it" }
        val map = LocalPythonInterpreter.execute("items = {$pairs}")
        assertFalse(map.ok)
        assertTrue(map.stderr.contains("dict literal exceeds"))
    }

    @Test
    fun pythonStringRepetitionAcceptsExactBudgetAndRejectsOverflow() {
        val exact = LocalPythonInterpreter.execute(
            """
            value = "x" * 16000
            print(len(value))
            """.trimIndent()
        )
        assertTrue(exact.stderr, exact.ok)
        assertEquals("16000", exact.stdout)

        val overflow = LocalPythonInterpreter.execute("""value = "x" * 16001""")
        assertFalse(overflow.ok)
        assertTrue(overflow.stderr.contains("repeated string exceeds"))
    }

    @Test
    fun pythonLongRangeRemainsCorrectAndBounded() {
        val result = LocalPythonInterpreter.execute("print(range(1, 6))")
        assertTrue(result.stderr, result.ok)
        assertTrue(result.stdout.replace(" ", "").contains("[1,2,3,4,5]"))
    }
}
