package com.example.data.runtime

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PolyglotExtensionSafetyTest {
    @Test
    fun bloodInterpreterRunsBoundedOfflineProgram() {
        val result = LocalBloodInterpreter.execute(
            """
            fn main() {
                println_str("Blood ready");
            }
            """.trimIndent()
        )
        assertTrue(result.stderr, result.ok)
        assertTrue(result.stdout.contains("Blood ready"))
    }

    @Test
    fun mungilInterpreterRunsBilingualOfflineProgram() {
        val result = LocalMungilInterpreter.execute(
            """
            tetap nama = "Forge"
            cetak("Mungil siap:", nama)
            """.trimIndent()
        )
        assertTrue(result.stderr, result.ok)
        assertTrue(result.stdout.contains("Mungil siap: Forge"))
    }

    @Test
    fun bloodRejectsOversizedSourceAndDeepNesting() {
        assertFalse(LocalBloodInterpreter.execute(" ".repeat(64_001)).ok)
        assertFalse(LocalBloodInterpreter.execute("(".repeat(60) + "1" + ")".repeat(60)).ok)
    }

    @Test
    fun mungilRejectsOversizedSourceAndDeepNesting() {
        assertFalse(LocalMungilInterpreter.execute(" ".repeat(64_001)).ok)
        assertFalse(LocalMungilInterpreter.execute("(".repeat(60) + "1" + ")".repeat(60)).ok)
    }

    @Test
    fun tokenAndCollectionBudgetsRejectAdversarialInputs() {
        val tokenFlood = "1;".repeat(9_000)
        assertFalse(LocalBloodInterpreter.execute(tokenFlood).ok)
        assertFalse(LocalMungilInterpreter.execute(tokenFlood).ok)
        val collectionFlood = "[" + List(4_100) { "1" }.joinToString(",") + "]"
        assertFalse(LocalBloodInterpreter.execute("fn main() { let values = $collectionFlood; }").ok)
        assertFalse(LocalMungilInterpreter.execute("var values = $collectionFlood").ok)
    }
}
