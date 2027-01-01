package com.example.ui.components

import android.content.ClipDescription
import android.content.ClipboardManager
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class ClipboardCopyTest {
    @Test
    fun copyTextToClipboard_marksSensitiveClipWithoutChangingText() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val clipboard = context.getSystemService(ClipboardManager::class.java)
        assertTrue(copyTextToClipboard(context, "provider key", "test-secret", sensitive = true))

        val clip = clipboard.primaryClip
        assertEquals("test-secret", clip?.getItemAt(0)?.text?.toString())
        assertTrue(
            clip?.description?.extras?.getBoolean(ClipDescription.EXTRA_IS_SENSITIVE) == true
        )
    }

    @Test
    fun copyTextToClipboard_copiesOrdinaryTextWithoutSensitiveFlag() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val clipboard = context.getSystemService(ClipboardManager::class.java)
        assertTrue(copyTextToClipboard(context, "Brain context", "safe-context"))

        val clip = clipboard.primaryClip
        assertEquals("safe-context", clip?.getItemAt(0)?.text?.toString())
        assertTrue(
            clip?.description?.extras?.getBoolean(ClipDescription.EXTRA_IS_SENSITIVE) != true
        )
    }
}
