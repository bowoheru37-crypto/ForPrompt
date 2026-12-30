package com.example.data.io

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class WorkspaceBundleIoTest {

    @Test
    fun parsesVersionedBackupAndPreservesProjectAndBrainMetadata() {
        val json = JSONObject()
            .put("format", "forge-studio-backup")
            .put("version", 2)
            .put("customInstruction", "Keep the code concise")
            .put("visualTier", "balanced")
            .put("selectedPresetKey", "mobileGame")
            .put(
                "projects",
                JSONArray().put(
                    JSONObject()
                        .put("title", "Sample game")
                        .put("kind", "GAME")
                        .put("prompt", "Create a platform game")
                        .put("code", "fun main() = Unit")
                        .put("language", "kotlin")
                        .put("aspectRatio", "16:9")
                        .put("resolution", "720p")
                        .put("modelName", "test-model")
                        .put("tags", "game,mobile")
                        .put("starred", true)
                )
            )
            .put(
                "brainItems",
                JSONArray().put(
                    JSONObject()
                        .put("category", "SKILL")
                        .put("title", "Safe coding")
                        .put("content", "Validate all untrusted input.")
                        .put("enabled", false)
                        .put("tags", "security,kotlin")
                )
            )
            .toString()

        val bundle = WorkspaceBundleIo.parseImportedJson(json).getOrThrow()
        val project = bundle.projects.single()
        val brainItem = bundle.brainItems.single()

        assertEquals("Sample game", project.title)
        assertEquals("Create a platform game", project.prompt)
        assertEquals("kotlin", project.language)
        assertEquals("16:9", project.aspectRatio)
        assertEquals("720p", project.resolution)
        assertEquals("test-model", project.modelName)
        assertEquals(listOf("game", "mobile"), project.tags)
        assertTrue(project.starred)
        assertEquals("Safe coding", brainItem.title)
        assertFalse(brainItem.enabled)
        assertEquals(listOf("security", "kotlin"), brainItem.tags)
        assertEquals("Keep the code concise", bundle.customInstruction)
        assertEquals("balanced", bundle.visualTierId)
        assertEquals("mobileGame", bundle.selectedPresetKey)
    }

    @Test
    fun parsesSupportedSkillsExport() {
        val json = JSONObject()
            .put("format", "forge-studio-skills")
            .put("version", 1)
            .put(
                "skills",
                JSONArray().put(
                    JSONObject()
                        .put("title", "Prompt review")
                        .put("content", "Review before execution.")
                        .put("enabled", true)
                        .put("tags", "prompt,review")
                )
            )
            .toString()

        val bundle = WorkspaceBundleIo.parseImportedJson(json).getOrThrow()

        assertTrue(bundle.projects.isEmpty())
        assertEquals(1, bundle.brainItems.size)
        assertEquals("Prompt review", bundle.brainItems.single().title)
        assertEquals(listOf("prompt", "review"), bundle.brainItems.single().tags)
        assertEquals(null, bundle.selectedPresetKey)
    }

    @Test
    fun rejectsUnknownFormatOrVersion() {
        val json = """{"format":"forge-studio-backup","version":99}"""

        assertTrue(WorkspaceBundleIo.parseImportedJson(json).isFailure)
    }

    @Test
    fun rejectsProjectArrayAboveSafetyLimitInsteadOfTruncating() {
        val projects = JSONArray()
        repeat(101) { index ->
            projects.put(
                JSONObject()
                    .put("title", "Project $index")
                    .put("kind", "CODE")
                    .put("code", "content")
            )
        }
        val json = JSONObject()
            .put("format", "forge-studio-backup")
            .put("version", 2)
            .put("projects", projects)
            .toString()

        assertTrue(WorkspaceBundleIo.parseImportedJson(json).isFailure)
    }

    @Test
    fun rejectsImportAboveByteLimit() {
        val json = JSONObject()
            .put("format", "forge-studio-backup")
            .put("version", 2)
            .put("customInstruction", "x".repeat(WorkspaceBundleIo.MAX_TEXT_IMPORT_BYTES))
            .toString()

        assertTrue(WorkspaceBundleIo.parseImportedJson(json).isFailure)
    }

    @Test
    fun rejectsOversizedRawInputBeforeJsonParsing() {
        val raw = "x".repeat(WorkspaceBundleIo.MAX_TEXT_IMPORT_BYTES + 1)

        assertTrue(WorkspaceBundleIo.parseImportedJson(raw).isFailure)
    }

    @Test
    fun exportRejectsOutputThatCannotBeImportedWithinTheSameLimit() {
        val error = org.junit.Assert.assertThrows(IllegalArgumentException::class.java) {
            WorkspaceBundleIo.exportWorkspaceJson(
                projects = emptyList(),
                brainItems = emptyList(),
                customInstruction = "x".repeat(WorkspaceBundleIo.MAX_TEXT_IMPORT_BYTES),
                visualTierId = "balanced",
                selectedPresetKey = "default"
            )
        }

        assertTrue(error.message.orEmpty().contains("200 KiB"))
    }
}
