package com.example

import com.example.data.ai.AudioEngine
import com.example.data.runtime.JsWasmSandboxRunner
import com.example.data.runtime.LocalLuaInterpreter
import com.example.data.runtime.LocalPythonInterpreter
import com.example.data.runtime.WatAssembler
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * Pure-JVM unit tests for Pass 13 codec/audio synthesis, WAT-to-WASM compilation,
 * JS/WASM sandbox input guards, and Python/Lua interpreter correctness & safety bounds.
 */
class CodecCompilerInterpreterUnitTest {

    @Test
    fun audioWavHeaderAndPcmSynthesis_areValidAndFilterNonFiniteNotes() {
        val notes = listOf(440.0, Double.NaN, Double.POSITIVE_INFINITY, 554.37, Double.NEGATIVE_INFINITY)
        val filtered = AudioEngine.filterFiniteNotes(notes)
        assertEquals(listOf(440.0, 554.37), filtered)

        val pcm = AudioEngine.synthesizePcmBytes(notes, bpm = 120, sampleRate = 22_050)
        assertTrue(pcm.isNotEmpty())
        assertEquals(0, pcm.size % 2)

        val header = AudioEngine.buildWavHeader(pcm.size, sampleRate = 22_050)
        assertEquals(44, header.size)
        val bb = ByteBuffer.wrap(header).order(ByteOrder.LITTLE_ENDIAN)
        assertEquals("RIFF", String(header.copyOfRange(0, 4), Charsets.US_ASCII))
        assertEquals(36 + pcm.size, bb.getInt(4))
        assertEquals("WAVE", String(header.copyOfRange(8, 12), Charsets.US_ASCII))
        assertEquals("fmt ", String(header.copyOfRange(12, 16), Charsets.US_ASCII))
        assertEquals(16, bb.getInt(16))
        assertEquals(1.toShort(), bb.getShort(20)) // PCM
        assertEquals(1.toShort(), bb.getShort(22)) // mono
        assertEquals(22_050, bb.getInt(24))
        assertEquals(44_100, bb.getInt(28))
        assertEquals(2.toShort(), bb.getShort(32))
        assertEquals(16.toShort(), bb.getShort(34))
        assertEquals("data", String(header.copyOfRange(36, 40), Charsets.US_ASCII))
        assertEquals(pcm.size, bb.getInt(40))

        assertEquals(0, AudioEngine.synthesizePcmBytes(listOf(Double.NaN), bpm = 120).size)
        assertEquals(0, AudioEngine.synthesizePcmBytes(emptyList(), bpm = 120).size)
    }

    @Test
    fun watAssembler_deduplicatesTypesAndSupportsHexLiterals() {
        val wat = """
            (module
              (func ${'$'}add (export "add") (param i32 i32) (result i32)
                (i32.add (local.get 0) (local.get 1)))
              (func ${'$'}sub (export "sub") (param i32 i32) (result i32)
                (i32.sub (local.get 0) (local.get 1)))
              (func (export "magic") (result i32)
                (i32.const 0x10))
              (func (export "neg") (result i32)
                (i32.const -0x04))
            )
        """.trimIndent()

        val bytes = WatAssembler.assemble(wat).getOrThrow()
        assertArrayEquals(
            byteArrayOf(0x00, 0x61, 0x73, 0x6D, 0x01, 0x00, 0x00, 0x00),
            bytes.copyOfRange(0, 8)
        )
        // Section 1 (Type): id=1, size, count=2 unique signatures ((i32,i32)->i32 and ()->i32)
        assertEquals(1, bytes[8].toInt())
        assertEquals(2, bytes[10].toInt())
    }

    @Test
    fun watAssembler_rejectsInvalidTypesLiteralsExportsAndDeepNesting() {
        val badType = "(module (func (export \"f\") (param f32) (result f32) (i32.const 1)))"
        assertTrue(WatAssembler.assemble(badType).isFailure)

        val badIfResult = "(module (func (export \"f\") (result i32) (i32.const 1) if (result f64) (i32.const 1) else (i32.const 2) end))"
        assertTrue(WatAssembler.assemble(badIfResult).isFailure)

        val badConst = "(module (func (export \"f\") (result i32) (i32.const abc)))"
        assertTrue(WatAssembler.assemble(badConst).isFailure)

        val blankExport = "(module (func (export \"  \") (result i32) (i32.const 0)))"
        assertTrue(WatAssembler.assemble(blankExport).isFailure)

        val deep = "(".repeat(80) + "module" + ")".repeat(80)
        assertTrue(WatAssembler.assemble(deep).isFailure)

        val trailing = "(module (func (export \"f\") (result i32) (i32.const 0))) extra"
        assertTrue(WatAssembler.assemble(trailing).isFailure)
    }

    @Test
    fun sandboxValidators_enforceWasmHeaderAndInputCaps() {
        val validWasm = WatAssembler.assemble(
            "(module (func (export \"ok\") (result i32) (i32.const 42)))"
        ).getOrThrow()
        assertTrue(JsWasmSandboxRunner.validateWasmBinary(validWasm).isSuccess)
        assertTrue(JsWasmSandboxRunner.validateWasmBinary(ByteArray(0)).isFailure)
        assertTrue(JsWasmSandboxRunner.validateWasmBinary(byteArrayOf(0, 1, 2)).isFailure)
        assertTrue(
            JsWasmSandboxRunner.validateWasmBinary(
                byteArrayOf(0x7F, 0x45, 0x4C, 0x46, 0x01, 0x00, 0x00, 0x00)
            ).isFailure
        )
        assertTrue(
            JsWasmSandboxRunner.validateWasmBinary(
                byteArrayOf(0x00, 0x61, 0x73, 0x6D, 0x02, 0x00, 0x00, 0x00)
            ).isFailure
        )
        assertTrue(
            JsWasmSandboxRunner.validateWasmBinary(
                ByteArray(JsWasmSandboxRunner.MAX_WASM_BYTES + 1)
            ).isFailure
        )

        assertTrue(JsWasmSandboxRunner.validateJsInputs("console.log(1)", "", "").isSuccess)
        assertTrue(
            JsWasmSandboxRunner.validateJsInputs(
                "x".repeat(JsWasmSandboxRunner.MAX_CODE_CHARS + 1), "", ""
            ).isFailure
        )
        assertTrue(
            JsWasmSandboxRunner.validateJsInputs(
                "1", "x".repeat(JsWasmSandboxRunner.MAX_STDIN_CHARS + 1), ""
            ).isFailure
        )
        assertTrue(
            JsWasmSandboxRunner.validateJsInputs(
                "1", "", "x".repeat(JsWasmSandboxRunner.MAX_PROBE_CHARS + 1)
            ).isFailure
        )
    }

    @Test
    fun pythonInterpreter_guardsDivisionByZeroOverflowRangeAndStringCap() {
        val divZero = LocalPythonInterpreter.execute("print(10 / 0)")
        assertFalse(divZero.ok)
        assertTrue(divZero.stderr.contains("ZeroDivisionError"))

        val floorDivZero = LocalPythonInterpreter.execute("print(10 // 0)")
        assertFalse(floorDivZero.ok)
        assertTrue(floorDivZero.stderr.contains("ZeroDivisionError"))

        val modZero = LocalPythonInterpreter.execute("print(10 % 0)")
        assertFalse(modZero.ok)
        assertTrue(modZero.stderr.contains("ZeroDivisionError"))

        val rangeZero = LocalPythonInterpreter.execute("print(range(0, 10, 0))")
        assertFalse(rangeZero.ok)
        assertTrue(rangeZero.stderr.contains("ValueError"))

        val powOverflow = LocalPythonInterpreter.execute("print(10 ** 10000)")
        assertFalse(powOverflow.ok)
        assertTrue(powOverflow.stderr.contains("OverflowError"))

        val bigStr = LocalPythonInterpreter.execute("""
            s = "a" * 500
            for i in range(40):
                s = s + ("b" * 500)
        """.trimIndent())
        assertFalse(bigStr.ok)
        assertTrue(bigStr.stderr.contains("MemoryError"))

        val bigAppend = LocalPythonInterpreter.execute("""
            items = []
            for i in range(2600):
                items.append(i)
                items.append(i)
        """.trimIndent())
        assertFalse(bigAppend.ok)
        assertTrue(bigAppend.stderr.contains("MemoryError"))

        val bigJoin = LocalPythonInterpreter.execute("""
            parts = []
            for i in range(18):
                parts.append("x" * 1000)
            out = ",".join(parts)
        """.trimIndent())
        assertFalse(bigJoin.ok)
        assertTrue(bigJoin.stderr.contains("MemoryError"))

        val ok = LocalPythonInterpreter.execute("""
            print(sum(range(1, 6)))
            print('-'.join(['a', 'b', 'c']))
        """.trimIndent())
        assertTrue(ok.ok)
        assertEquals("15\na-b-c", ok.stdout)
    }

    @Test
    fun luaInterpreter_fixesNumberConcatTokenizerAndGuardsNonFiniteForAndStringCap() {
        val concatNums = LocalLuaInterpreter.execute("""
            print(1..2)
            print(3.5.."x")
        """.trimIndent())
        assertTrue(concatNums.stderr, concatNums.ok)
        assertEquals("12\n3.5x", concatNums.stdout)

        val nanLoop = LocalLuaInterpreter.execute("""
            local bad = 0 / 0
            for i = 1, 5, bad do
                print(i)
            end
        """.trimIndent())
        assertFalse(nanLoop.ok)
        assertTrue(nanLoop.stderr.contains("finite"))

        val bigRep = LocalLuaInterpreter.execute("""
            local s = string.rep("abcdefghij", 400)
            local t = s .. s .. s .. s .. s
            print(#t)
        """.trimIndent())
        assertFalse(bigRep.ok)
        assertTrue(bigRep.stderr.contains("exceeds"))
    }
}
