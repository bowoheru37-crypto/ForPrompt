package com.example.data.repository

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ForgeRepositoryConfigTest {

    @Test
    fun missingFirebaseConfigurationKeepsWorkspaceInLocalMode() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val repository = ForgeRepository(context, "local_guest")

        assertFalse(repository.isCloudAuthorized)
        assertEquals("Local Test Mode", repository.syncStatus.value.lastSyncedLabel)
    }
}
