package com.example.data.ai

import com.example.data.CachedBrainItemEntity
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GeminiServicePromptSafetyTest {
    @Test
    fun brainInjectionSkipsDisabledAndWhitespaceOnlyEntries() {
        val service = GeminiService()
        val items = listOf(
            item("disabled", "Disabled", "must-not-appear", enabled = false),
            item("blank", "Blank", "   \n\t", enabled = true),
            item("valid", "Valid", "bounded context", enabled = true)
        )

        val injected = service.buildBrainInjection(items)
        assertFalse(injected.contains("Disabled"))
        assertFalse(injected.contains("Blank"))
        assertTrue(injected.contains("Valid"))
        assertTrue(injected.contains("bounded context"))
        assertTrue(injected.length <= 4_800)
    }

    @Test
    fun brainInjectionNeverExceedsContextCharacterBudget() {
        val service = GeminiService()
        val items = (1..20).map { index ->
            item("item-$index", "Rule $index", "x".repeat(500), enabled = true)
        }
        val injected = service.buildBrainInjection(items)
        assertTrue(injected.length <= 4_800)
    }

    private fun item(id: String, title: String, content: String, enabled: Boolean) =
        CachedBrainItemEntity(
            id = id,
            userId = "local_guest",
            category = "KNOWLEDGE",
            title = title,
            content = content,
            enabled = enabled,
            tagsCsv = "",
            updatedAtMs = 0L,
            synced = true
        )
}
