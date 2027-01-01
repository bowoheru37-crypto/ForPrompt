package com.example

import android.content.Context
import android.content.pm.ApplicationInfo
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.xmlpull.v1.XmlPullParser

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class BackupPolicyTest {

    private fun exclusions(resourceId: Int): Set<Pair<String, String>> {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val parser = context.resources.getXml(resourceId)
        val result = linkedSetOf<Pair<String, String>>()
        try {
            var event = parser.eventType
            while (event != XmlPullParser.END_DOCUMENT) {
                if (event == XmlPullParser.START_TAG && parser.name == "exclude") {
                    val domain = parser.getAttributeValue(null, "domain").orEmpty()
                    val path = parser.getAttributeValue(null, "path").orEmpty()
                    result += domain to path
                }
                event = parser.next()
            }
        } finally {
            parser.close()
        }
        return result
    }

    @Test
    fun debugVariantDisablesApplicationBackup() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val backupEnabled = context.applicationInfo.flags and ApplicationInfo.FLAG_ALLOW_BACKUP != 0
        assertFalse("Debug variant must not be eligible for cloud backup or device transfer", backupEnabled)
    }

    @Test
    fun legacyAutoBackupExcludesDeviceBoundKeysCloneAndRoomCache() {
        val actual = exclusions(R.xml.backup_rules)
        assertTrue("Debug App Check tokens and provider keys must never enter Auto Backup",
            ("sharedpref" to ".") in actual)
        assertTrue("Large repository clones must not enter Auto Backup",
            ("file" to "cloned_repos") in actual)
        listOf(
            "forge_studio_offline.db",
            "forge_studio_offline.db-shm",
            "forge_studio_offline.db-wal",
            "forge_studio_offline.db-journal"
        ).forEach { file ->
            assertTrue("Room database sidecar missing from backup exclusions: $file",
                ("database" to file) in actual)
        }
    }

    @Test
    fun android12CloudBackupExcludesVaultClonesAndRoomCache() {
        val actual = exclusions(R.xml.data_extraction_rules)
        assertTrue("All debug SharedPreferences must be excluded from cloud backup", ("sharedpref" to ".") in actual)
        assertTrue(("file" to "cloned_repos") in actual)
        assertTrue(("database" to "forge_studio_offline.db") in actual)
        assertTrue(("database" to "forge_studio_offline.db-shm") in actual)
        assertTrue(("database" to "forge_studio_offline.db-wal") in actual)
        assertTrue(("database" to "forge_studio_offline.db-journal") in actual)
    }

    @Test
    fun deviceTransferNeverMovesDeviceBoundVaultOrClonedRepositories() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val parser = context.resources.getXml(R.xml.data_extraction_rules)
        var section = ""
        val deviceTransfer = linkedSetOf<Pair<String, String>>()
        try {
            var event = parser.eventType
            while (event != XmlPullParser.END_DOCUMENT) {
                if (event == XmlPullParser.START_TAG) {
                    if (parser.name == "device-transfer") section = "device-transfer"
                    if (parser.name == "exclude" && section == "device-transfer") {
                        deviceTransfer += parser.getAttributeValue(null, "domain").orEmpty() to
                            parser.getAttributeValue(null, "path").orEmpty()
                    }
                } else if (event == XmlPullParser.END_TAG && parser.name == "device-transfer") {
                    section = ""
                }
                event = parser.next()
            }
        } finally {
            parser.close()
        }
        assertTrue("All debug SharedPreferences must be excluded from device transfer", ("sharedpref" to ".") in deviceTransfer)
        assertTrue(("file" to "cloned_repos") in deviceTransfer)
        assertFalse("Room cache remains eligible for device transfer by policy",
            ("database" to "forge_studio_offline.db") in deviceTransfer)
    }
}
