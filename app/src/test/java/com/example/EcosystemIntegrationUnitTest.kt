package com.example

import com.example.data.BrainCategory
import com.example.data.CachedConnectorEntity
import com.example.data.ConnectorKind
import com.example.data.EcosystemCatalog
import com.example.data.runtime.RuntimeLanguage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class EcosystemIntegrationUnitTest {

    private fun pluginRow(id: String, endpoint: String, enabled: Boolean): CachedConnectorEntity =
        CachedConnectorEntity(
            id = id,
            userId = "local_guest",
            kind = ConnectorKind.PLUGIN.name,
            name = id,
            endpointOrRepo = endpoint,
            modelId = "",
            description = "",
            enabled = enabled,
            hasKey = false,
            updatedAtMs = 1L,
            synced = true
        )

    @Test
    fun defaultPluginsHaveUniqueTypedEndpointsAndValidSchemes() {
        val expectedConstants = setOf(
            EcosystemCatalog.PLUGIN_GOOGLE_SEARCH,
            EcosystemCatalog.PLUGIN_WEBVIEW_PREVIEW,
            EcosystemCatalog.PLUGIN_AUTO_BRAIN,
            EcosystemCatalog.PLUGIN_SAF_BUNDLE,
            EcosystemCatalog.PLUGIN_LOCAL_V8_WASM,
            EcosystemCatalog.PLUGIN_LOCAL_MICRO_ENGINES,
            EcosystemCatalog.PLUGIN_WANDBOX_CLOUD,
            EcosystemCatalog.PLUGIN_GITHUB_CLONER
        )
        val endpoints = EcosystemCatalog.defaultPlugins.map { it.endpoint }
        assertEquals(8, endpoints.size)
        assertEquals(endpoints.size, endpoints.toSet().size)
        assertEquals(expectedConstants, EcosystemCatalog.builtInEndpoints)
        EcosystemCatalog.defaultPlugins.forEach { seed ->
            assertTrue("blank name", seed.name.isNotBlank())
            assertTrue("blank description", seed.description.isNotBlank())
            assertTrue(
                "unexpected scheme for ${seed.endpoint}",
                seed.endpoint.startsWith("tool://") ||
                    seed.endpoint.startsWith("runtime://") ||
                    seed.endpoint.startsWith("https://")
            )
        }
    }

    @Test
    fun isBuiltInEndpointSeparatesCorePluginsFromCustomWebhooks() {
        assertTrue(EcosystemCatalog.isBuiltInEndpoint(EcosystemCatalog.PLUGIN_WANDBOX_CLOUD))
        assertTrue(EcosystemCatalog.isBuiltInEndpoint(EcosystemCatalog.PLUGIN_GITHUB_CLONER))
        assertFalse(EcosystemCatalog.isBuiltInEndpoint("https://hooks.example.com/forge"))
        assertFalse(EcosystemCatalog.isBuiltInEndpoint("webhook://local"))
    }

    @Test
    fun isPluginEnabledForDefaultsOpenAndHonorsToggleState() {
        // Fresh unseeded state defaults to enabled
        assertTrue(EcosystemCatalog.isPluginEnabledFor(emptyList(), EcosystemCatalog.PLUGIN_WEBVIEW_PREVIEW))

        val disabled = listOf(pluginRow("preview", EcosystemCatalog.PLUGIN_WEBVIEW_PREVIEW, enabled = false))
        assertFalse(EcosystemCatalog.isPluginEnabledFor(disabled, EcosystemCatalog.PLUGIN_WEBVIEW_PREVIEW))
        // Unrelated endpoint stays enabled
        assertTrue(EcosystemCatalog.isPluginEnabledFor(disabled, EcosystemCatalog.PLUGIN_GOOGLE_SEARCH))

        val reEnabled = listOf(
            pluginRow("old", EcosystemCatalog.PLUGIN_SAF_BUNDLE, enabled = false),
            pluginRow("new", EcosystemCatalog.PLUGIN_SAF_BUNDLE, enabled = true)
        )
        assertTrue(EcosystemCatalog.isPluginEnabledFor(reEnabled, EcosystemCatalog.PLUGIN_SAF_BUNDLE))
    }

    @Test
    fun onDeviceLanguagesMapToExpectedRuntimePluginEndpoints() {
        assertEquals(
            EcosystemCatalog.PLUGIN_LOCAL_V8_WASM,
            EcosystemCatalog.onDevicePluginEndpointFor(RuntimeLanguage.NODE_JS.id)
        )
        assertEquals(
            EcosystemCatalog.PLUGIN_LOCAL_V8_WASM,
            EcosystemCatalog.onDevicePluginEndpointFor(RuntimeLanguage.WASM.id)
        )
        listOf(
            RuntimeLanguage.LUA,
            RuntimeLanguage.PYTHON,
            RuntimeLanguage.BLOOD,
            RuntimeLanguage.MUNGIL
        ).forEach { lang ->
            assertEquals(
                "wrong endpoint for ${lang.id}",
                EcosystemCatalog.PLUGIN_LOCAL_MICRO_ENGINES,
                EcosystemCatalog.onDevicePluginEndpointFor(lang.id)
            )
        }
    }

    @Test
    fun allBrainSeedsAreUniqueAndCompleteAcrossCategories() {
        val all = EcosystemCatalog.allBrainSeeds
        assertEquals(
            EcosystemCatalog.knowledgePack.size +
                EcosystemCatalog.memoryPack.size +
                EcosystemCatalog.skillsPack.size,
            all.size
        )
        val titlesLower = all.map { it.title.trim().lowercase() }
        assertEquals("duplicate brain seed title", titlesLower.size, titlesLower.toSet().size)
        assertTrue(all.any { it.category == BrainCategory.KNOWLEDGE })
        assertTrue(all.any { it.category == BrainCategory.MEMORY })
        assertTrue(all.any { it.category == BrainCategory.SKILL })
        all.forEach { seed ->
            assertTrue("blank content for ${seed.title}", seed.content.isNotBlank())
            assertTrue("empty tags for ${seed.title}", seed.tags.isNotEmpty())
        }
    }
}
