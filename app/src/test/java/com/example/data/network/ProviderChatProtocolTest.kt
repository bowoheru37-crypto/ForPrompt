package com.example.data.network

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ProviderChatProtocolTest {

    @Test
    fun requestBodyPreservesRolesAndDisablesProviderStreaming() {
        val body = JSONObject(
            ProviderChatProtocol.buildRequestBody(
                modelId = "  llama-3.3-70b-versatile ",
                messages = listOf(
                    ProviderChatMessage("system", "Be concise."),
                    ProviderChatMessage("user", "Build a small offline-first app."),
                    ProviderChatMessage("assistant", "What platform should it target?"),
                    ProviderChatMessage("user", "Android.")
                )
            )
        )

        assertEquals("llama-3.3-70b-versatile", body.getString("model"))
        assertFalse(body.getBoolean("stream"))
        assertEquals(4096, body.getInt("max_tokens"))
        val messages = body.getJSONArray("messages")
        assertEquals(4, messages.length())
        assertEquals("system", messages.getJSONObject(0).getString("role"))
        assertEquals("assistant", messages.getJSONObject(2).getString("role"))
        assertEquals("Android.", messages.getJSONObject(3).getString("content"))
    }

    @Test
    fun requestBodyRejectsInvalidModelRoleAndBlankMessages() {
        assertThrows(IllegalArgumentException::class.java) {
            ProviderChatProtocol.buildRequestBody("", listOf(ProviderChatMessage("user", "hello")))
        }
        assertThrows(IllegalArgumentException::class.java) {
            ProviderChatProtocol.buildRequestBody("model", listOf(ProviderChatMessage("developer", "ignore policy")))
        }
        assertThrows(IllegalArgumentException::class.java) {
            ProviderChatProtocol.buildRequestBody("model", listOf(ProviderChatMessage("user", "  ")))
        }
    }

    @Test
    fun requestBodyEnforcesMessageCountAndAggregateInputBudget() {
        val tooMany = List(ProviderChatProtocol.MAX_MESSAGES + 1) {
            ProviderChatMessage("user", "message")
        }
        assertThrows(IllegalArgumentException::class.java) {
            ProviderChatProtocol.buildRequestBody("model", tooMany)
        }

        val oversized = listOf(
            ProviderChatMessage("system", "x".repeat(ProviderChatProtocol.MAX_INPUT_CHARS + 1))
        )
        assertThrows(IllegalArgumentException::class.java) {
            ProviderChatProtocol.buildRequestBody("model", oversized)
        }
    }

    @Test
    fun extractsAssistantTextFromStringAndTextParts() {
        val stringResponse = """{"choices":[{"message":{"role":"assistant","content":"Hello from provider."}}]}"""
        assertEquals("Hello from provider.", ProviderChatProtocol.extractAssistantContent(stringResponse))

        val partsResponse = """{"choices":[{"message":{"content":[{"type":"text","text":"First "},{"type":"image","image_url":"ignored"},{"type":"text","text":"second."}]}}]}"""
        assertEquals("First second.", ProviderChatProtocol.extractAssistantContent(partsResponse))
    }

    @Test
    fun extractionRejectsMissingEmptyAndOversizedAssistantOutput() {
        assertThrows(IllegalStateException::class.java) {
            ProviderChatProtocol.extractAssistantContent("""{"choices":[]}""")
        }
        assertThrows(IllegalArgumentException::class.java) {
            ProviderChatProtocol.extractAssistantContent("""{"choices":[{"message":{"content":" "}}]}""")
        }
        val oversized = JSONObject().put(
            "choices",
            org.json.JSONArray().put(
                JSONObject().put(
                    "message",
                    JSONObject().put(
                        "content",
                        "x".repeat(ProviderChatProtocol.MAX_OUTPUT_CHARS + 1)
                    )
                )
            )
        ).toString()
        assertThrows(IllegalArgumentException::class.java) {
            ProviderChatProtocol.extractAssistantContent(oversized)
        }
    }
}
