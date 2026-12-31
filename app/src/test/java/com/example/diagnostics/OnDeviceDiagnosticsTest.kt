package com.example.diagnostics

import android.content.Context
import android.os.Environment
import androidx.test.core.app.ApplicationProvider
import java.io.File
import java.util.zip.ZipFile
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28])
class OnDeviceDiagnosticsTest {
    @Test
    fun runAndExport_writesBoundedEvidenceArchiveWithManifest() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val result = OnDeviceDiagnostics.runAndExport(context)

        assertTrue(result.location.contains("Diagnostics"))
        assertTrue(result.passed > 0)
        assertEquals(0, result.failed)
        assertTrue(result.sha256.matches(Regex("[0-9a-f]{64}")))

        val folder = File(
            context.getExternalFilesDir(Environment.DIRECTORY_DOCUMENTS) ?: context.filesDir,
            "Diagnostics"
        )
        val archiveName = result.location.substringAfterLast('/')
        val archive = File(folder, archiveName)
        assertTrue("Diagnostics ZIP should exist at the exact returned location", archive.isFile)
        ZipFile(archive).use { zip ->
            listOf(
                "Complete_Test_Report.html",
                "test-results.json",
                "execution-log.txt",
                "performance-metrics.json",
                "security-audit.json",
                "acceptance-summary.md",
                "SHA256SUMS.txt"
            ).forEach { name -> assertNotNull("Missing archive entry $name", zip.getEntry(name)) }
            val report = zip.getInputStream(zip.getEntry("test-results.json")).bufferedReader().use { it.readText() }
            val reportJson = JSONObject(report)
            assertEquals("forgestudio.on-device-diagnostics/v1", reportJson.getString("schema"))
            assertTrue(reportJson.getJSONObject("app").has("sourceRevision"))
            val manifest = zip.getInputStream(zip.getEntry("SHA256SUMS.txt")).bufferedReader().use { it.readText() }
            assertTrue(manifest.contains("Complete_Test_Report.html"))
        }
    }
}
