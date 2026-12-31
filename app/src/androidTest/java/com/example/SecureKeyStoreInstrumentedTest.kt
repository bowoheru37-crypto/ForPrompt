package com.example

import android.content.Context
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.example.core.SecureKeyStore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class SecureKeyStoreInstrumentedTest {

    @Test
    fun providerKeysAreIsolatedByWorkspaceOwnerAndStoredEncrypted() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val ownerA = SecureKeyStore(context, "vault-isolation-owner-a")
        val ownerB = SecureKeyStore(context, "vault-isolation-owner-b")
        val providerId = "workspace_isolation_probe"
        val secretA = "owner-a-provider-secret-9f3d"
        val secretB = "owner-b-provider-secret-2a71"

        assertTrue(ownerA.removeKey(providerId))
        assertTrue(ownerB.removeKey(providerId))
        try {
            assertTrue(ownerA.saveKey(providerId, secretA))
            assertEquals(secretA, ownerA.getKey(providerId))
            assertNull("A different workspace must not read this credential.", ownerB.getKey(providerId))

            assertTrue(ownerB.saveKey(providerId, secretB))
            assertEquals(secretA, ownerA.getKey(providerId))
            assertEquals(secretB, ownerB.getKey(providerId))

            val storedValues = context
                .getSharedPreferences("forge_key_vault", Context.MODE_PRIVATE)
                .all
                .values
                .filterIsInstance<String>()
            assertFalse(storedValues.any { it.contains(secretA) || it.contains(secretB) })

            assertTrue(ownerA.removeKey(providerId))
            assertNull(ownerA.getKey(providerId))
            assertEquals("Removing one owner's key must not affect another owner.", secretB, ownerB.getKey(providerId))
        } finally {
            ownerA.removeKey(providerId)
            ownerB.removeKey(providerId)
        }
    }

    @Test
    fun providerKeyVaultEnforcesTheCanonicalCredentialSizeLimit() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val store = SecureKeyStore(context, "vault-size-limit-owner")
        val providerId = "bounded_key_probe"

        assertFalse(store.saveKey(providerId, "x".repeat(8_193)))
        assertFalse(store.saveKey("invalid provider id", "valid-secret"))
        assertTrue(store.saveKey(providerId, "y".repeat(8_192)))
        try {
            assertEquals("y".repeat(8_192), store.getKey(providerId))
        } finally {
            assertTrue(store.removeKey(providerId))
        }
    }

    @Test
    fun legacyCredentialAmbiguityMarkerPersistsAndIsolatedByWorkspaceOwner() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val ownerA = SecureKeyStore(context, "vault-legacy-marker-owner-a")
        val ownerB = SecureKeyStore(context, "vault-legacy-marker-owner-b")
        val markerId = "legacy_collision_shared_profile_name"

        assertTrue(ownerA.clearLegacyCredentialAmbiguous(markerId))
        assertTrue(ownerB.clearLegacyCredentialAmbiguous(markerId))
        try {
            assertFalse(ownerA.isLegacyCredentialAmbiguous(markerId))
            assertFalse(ownerB.isLegacyCredentialAmbiguous(markerId))

            assertTrue(ownerA.markLegacyCredentialAmbiguous(markerId))
            assertTrue(ownerA.isLegacyCredentialAmbiguous(markerId))
            assertFalse(
                "A different workspace must not inherit another owner's migration guard.",
                ownerB.isLegacyCredentialAmbiguous(markerId)
            )

            val reloadedOwnerA = SecureKeyStore(context, "vault-legacy-marker-owner-a")
            assertTrue(
                "The ambiguity marker must persist across SecureKeyStore instances.",
                reloadedOwnerA.isLegacyCredentialAmbiguous(markerId)
            )
            assertTrue(reloadedOwnerA.clearLegacyCredentialAmbiguous(markerId))
            assertFalse(ownerA.isLegacyCredentialAmbiguous(markerId))
        } finally {
            ownerA.clearLegacyCredentialAmbiguous(markerId)
            ownerB.clearLegacyCredentialAmbiguous(markerId)
        }
    }

    @Test
    fun rotatingAnOwnersVaultKeyPreservesWorkspaceIsolation() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val ownerA = SecureKeyStore(context, "vault-rotation-owner-a")
        val ownerB = SecureKeyStore(context, "vault-rotation-owner-b")
        val providerId = "rotation_probe"
        val secretA = "owner-a-fixture"
        val secretB = "owner-b-fixture"

        ownerA.removeKey(providerId)
        ownerB.removeKey(providerId)
        try {
            assertTrue(ownerA.saveKey(providerId, secretA))
            assertTrue(ownerB.saveKey(providerId, secretB))
            val originalAlias = ownerA.activeVaultKeyAlias()

            assertTrue(ownerA.rotateKey())
            assertTrue(originalAlias != ownerA.activeVaultKeyAlias())
            // Immediate repeated rotations must not reuse a timestamp-derived alias.
            assertTrue(ownerA.rotateKey())
            assertEquals(secretA, ownerA.getKey(providerId))
            assertEquals(secretB, ownerB.getKey(providerId))
            assertEquals(secretA, SecureKeyStore(context, "vault-rotation-owner-a").getKey(providerId))
        } finally {
            assertTrue(ownerA.removeKey(providerId))
            assertTrue(ownerB.removeKey(providerId))
        }
    }

}
