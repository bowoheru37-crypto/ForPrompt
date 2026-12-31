package com.example.core

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import android.util.Log
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.security.KeyStore
import java.util.LinkedHashMap
import java.util.UUID
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

private val Context.forgeDataStore by preferencesDataStore(name = "forge_studio_prefs")

class StudioPreferences(private val context: Context) {
    private val keyDarkMode = booleanPreferencesKey("dark_mode")
    private val keyActiveProviderId = stringPreferencesKey("active_provider_id")
    private val keyActiveChatModel = stringPreferencesKey("active_chat_model")
    private val keyVisualTier = stringPreferencesKey("visual_tier")
    private val keySelectedPresetKey = stringPreferencesKey("selected_preset_key")
    private val keyCustomInstruction = stringPreferencesKey("custom_instruction")
    private val keySandboxUrl = stringPreferencesKey("custom_sandbox_url")

    val darkModeFlow: Flow<Boolean> = context.forgeDataStore.data.map { prefs ->
        prefs[keyDarkMode] ?: true
    }

    val activeProviderIdFlow: Flow<String> = context.forgeDataStore.data.map { prefs ->
        prefs[keyActiveProviderId] ?: "firebase_ai_logic"
    }

    val activeChatModelFlow: Flow<String> = context.forgeDataStore.data.map { prefs ->
        prefs[keyActiveChatModel] ?: "BALANCED"
    }

    val visualTierFlow: Flow<String> = context.forgeDataStore.data.map { prefs ->
        prefs[keyVisualTier] ?: "potato"
    }

    val selectedPresetKeyFlow: Flow<String> = context.forgeDataStore.data.map { prefs ->
        prefs[keySelectedPresetKey] ?: "mobileGame"
    }

    val customInstructionFlow: Flow<String> = context.forgeDataStore.data.map { prefs ->
        prefs[keyCustomInstruction] ?: ""
    }

    val sandboxUrlFlow: Flow<String> = context.forgeDataStore.data.map { prefs ->
        prefs[keySandboxUrl] ?: ""
    }

    suspend fun setDarkMode(enabled: Boolean) {
        context.forgeDataStore.edit { it[keyDarkMode] = enabled }
    }

    suspend fun setActiveProvider(providerId: String) {
        context.forgeDataStore.edit { it[keyActiveProviderId] = providerId }
    }

    suspend fun setActiveChatModel(mode: String) {
        context.forgeDataStore.edit { it[keyActiveChatModel] = mode }
    }

    suspend fun setVisualTier(tierId: String) {
        context.forgeDataStore.edit { it[keyVisualTier] = tierId }
    }

    suspend fun setSelectedPresetKey(presetKey: String) {
        context.forgeDataStore.edit { it[keySelectedPresetKey] = presetKey }
    }

    suspend fun setCustomInstruction(instruction: String) {
        context.forgeDataStore.edit { it[keyCustomInstruction] = instruction.take(4000) }
    }

    suspend fun setSandboxUrl(url: String) {
        context.forgeDataStore.edit { it[keySandboxUrl] = url.trim().take(300) }
    }
}

/**
 * Local device-only API key vault encrypted with an owner-scoped Android Keystore AES-256-GCM key.
 * Provider credentials are isolated by the active workspace owner and never written to Firestore.
 */
class SecureKeyStore(context: Context, ownerId: String) {
    private val prefs = context.getSharedPreferences("forge_key_vault", Context.MODE_PRIVATE)
    private val ownerId = ownerId.trim().also {
        require(it.isNotEmpty() && it.length <= 128) { "A valid workspace owner is required." }
    }
    private val ownerNamespace = Base64.encodeToString(
        java.security.MessageDigest.getInstance("SHA-256")
            .digest(this.ownerId.toByteArray(Charsets.UTF_8))
            .copyOf(12),
        Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING
    )
    private val defaultKeyAlias = if (this.ownerId == LOCAL_GUEST_OWNER_ID) {
        LEGACY_GUEST_KEY_ALIAS
    } else {
        "forge_studio_vault_" + ownerNamespace
    }
    private val activeAliasPreference = "__vault_active_alias_" + ownerNamespace

    private fun activeKeyAlias(): String =
        prefs.getString(activeAliasPreference, null)
            ?.takeIf { KEY_ALIAS_PATTERN.matches(it) }
            ?: defaultKeyAlias

    private fun scopedStorageKey(providerId: String): String? {
        if (!PROVIDER_ID_PATTERN.matches(providerId)) return null
        return "k_" + ownerNamespace + "_" + providerId
    }

    private fun cacheSecretKey(alias: String, key: SecretKey): SecretKey {
        cachedSecretKeys[alias] = key
        while (cachedSecretKeys.size > MAX_CACHED_SECRET_KEYS) {
            val oldest = cachedSecretKeys.entries.iterator()
            if (oldest.hasNext()) {
                oldest.next()
                oldest.remove()
            }
        }
        return key
    }

    private fun getOrCreateSecretKey(alias: String = activeKeyAlias()): SecretKey = synchronized(vaultLock) {
        cachedSecretKeys[alias]?.let { return@synchronized it }
        val keyStore = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        val existing = keyStore.getKey(alias, null) as? SecretKey
        if (existing != null) {
            cacheSecretKey(alias, existing)
            return@synchronized existing
        }
        val keyGen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        val spec = KeyGenParameterSpec.Builder(
            alias,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .build()
        keyGen.init(spec)
        cacheSecretKey(alias, keyGen.generateKey())
    }

    private fun encryptWithKey(key: SecretKey, plainText: String): String {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key)
        val iv = cipher.iv
        val encrypted = cipher.doFinal(plainText.toByteArray(Charsets.UTF_8))
        val combined = ByteArray(iv.size + encrypted.size)
        System.arraycopy(iv, 0, combined, 0, iv.size)
        System.arraycopy(encrypted, 0, combined, iv.size, encrypted.size)
        return Base64.encodeToString(combined, Base64.NO_WRAP)
    }

    private fun decryptWithKey(key: SecretKey, encoded: String): String {
        require(encoded.length <= MAX_ENCODED_VALUE_CHARS) { "Encrypted credential exceeds the vault size limit." }
        val combined = Base64.decode(encoded, Base64.NO_WRAP)
        require(combined.size > GCM_IV_BYTES + GCM_TAG_BYTES &&
            combined.size <= MAX_ENCRYPTED_VALUE_BYTES) { "Encrypted credential has an invalid size." }
        val iv = combined.copyOfRange(0, GCM_IV_BYTES)
        val cipherText = combined.copyOfRange(GCM_IV_BYTES, combined.size)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, iv))
        return String(cipher.doFinal(cipherText), Charsets.UTF_8)
    }

    private fun createKeystoreKey(alias: String): SecretKey {
        val keyGen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        val spec = KeyGenParameterSpec.Builder(
            alias,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .build()
        keyGen.init(spec)
        return keyGen.generateKey()
    }

    private fun deleteKeystoreKey(alias: String) {
        runCatching {
            val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
            if (store.containsAlias(alias)) store.deleteEntry(alias)
        }
    }

    fun activeVaultKeyAlias(): String = activeKeyAlias()

    /**
     * Re-encrypts this workspace's scoped credentials with a new AES-256-GCM key.
     * Ciphertexts and the active alias are committed atomically. On write failure, original
     * ciphertexts and the old alias are restored; the candidate key is retained if rollback
     * itself fails so an in-memory preference state can never point at a deleted key.
     * Legacy local-guest entries remain on the legacy alias until migrated by saveKey().
     */
    fun rotateKey(): Boolean = synchronized(vaultLock) {
        val oldAlias = activeKeyAlias()
        val priorAliasValue = prefs.getString(activeAliasPreference, null)
        val newAlias = defaultKeyAlias + "_r_" + UUID.randomUUID().toString().replace("-", "")
        if (!KEY_ALIAS_PATTERN.matches(newAlias) || newAlias == oldAlias) return@synchronized false

        var candidateCreated = false
        var committed = false
        val originalCiphertexts = LinkedHashMap<String, String>()
        var candidateKey: SecretKey? = null
        try {
            val oldKey = getOrCreateSecretKey(oldAlias)
            candidateKey = createKeystoreKey(newAlias)
            candidateCreated = true
            val prefix = "k_" + ownerNamespace + "_"
            val editor = prefs.edit()
            prefs.all.forEach { (storedName, storedValue) ->
                if (storedName.startsWith(prefix)) {
                    val encoded = storedValue as? String
                        ?: throw IllegalStateException("Vault entry has an invalid stored type.")
                    originalCiphertexts[storedName] = encoded
                    val plainText = decryptWithKey(oldKey, encoded)
                    editor.putString(storedName, encryptWithKey(candidateKey, plainText))
                }
            }
            editor.putString(activeAliasPreference, newAlias)
            if (!editor.commit()) {
                val rollback = prefs.edit()
                originalCiphertexts.forEach { (key, value) -> rollback.putString(key, value) }
                if (priorAliasValue == null) rollback.remove(activeAliasPreference)
                else rollback.putString(activeAliasPreference, priorAliasValue)
                val rollbackSucceeded = rollback.commit()
                if (rollbackSucceeded) {
                    deleteKeystoreKey(newAlias)
                } else {
                    cacheSecretKey(newAlias, candidateKey)
                }
                return@synchronized false
            }
            committed = true
            cachedSecretKeys.remove(oldAlias)
            cacheSecretKey(newAlias, candidateKey)
            // The guest's old alias can still decrypt legacy unscoped entries.
            if (ownerId != LOCAL_GUEST_OWNER_ID) deleteKeystoreKey(oldAlias)
            true
        } catch (error: Exception) {
            if (candidateCreated && !committed) deleteKeystoreKey(newAlias)
            Log.e("SecureKeyStore", "Provider key rotation failed (" + error.javaClass.simpleName + ").")
            false
        }
    }

    fun saveKey(providerId: String, rawKey: String): Boolean = synchronized(vaultLock) {
        val storageKey = scopedStorageKey(providerId) ?: return@synchronized false
        if (rawKey.length > MAX_PROVIDER_KEY_CHARS) return@synchronized false
        try {
            val cleanKey = rawKey.trim()
            if (cleanKey.isEmpty()) {
                val editor = prefs.edit().remove(storageKey)
                if (ownerId == LOCAL_GUEST_OWNER_ID) editor.remove("k_" + providerId)
                return@synchronized editor.commit()
            }
            val keyBytes = cleanKey.toByteArray(Charsets.UTF_8)
            if (keyBytes.size > MAX_PROVIDER_KEY_BYTES) return@synchronized false

            val encoded = encryptWithKey(getOrCreateSecretKey(), cleanKey)
            val editor = prefs.edit().putString(storageKey, encoded)
            // Migrate the legacy unscoped entry only inside the local guest workspace.
            if (ownerId == LOCAL_GUEST_OWNER_ID) editor.remove("k_" + providerId)
            editor.commit()
        } catch (error: Exception) {
            // Never log exception messages or stack traces from cryptographic operations.
            Log.e("SecureKeyStore", "Provider key encryption failed (" + error.javaClass.simpleName + ").")
            false
        }
    }

    fun getKey(providerId: String): String? = synchronized(vaultLock) {
        val storageKey = scopedStorageKey(providerId) ?: return@synchronized null
        try {
            // Existing unscoped credentials are visible only to their original local guest context.
            val scopedValue = prefs.getString(storageKey, null)
            val isLegacyGuestValue = scopedValue == null && ownerId == LOCAL_GUEST_OWNER_ID
            val encoded = scopedValue
                ?: (if (isLegacyGuestValue) prefs.getString("k_" + providerId, null) else null)
                ?: return@synchronized null
            val alias = if (isLegacyGuestValue) defaultKeyAlias else activeKeyAlias()
            decryptWithKey(getOrCreateSecretKey(alias), encoded)
        } catch (error: Exception) {
            // Never log exception messages or stack traces from cryptographic operations.
            Log.e("SecureKeyStore", "Provider key decryption failed (" + error.javaClass.simpleName + ").")
            null
        }
    }

    fun removeKey(providerId: String): Boolean = synchronized(vaultLock) {
        val storageKey = scopedStorageKey(providerId) ?: return@synchronized false
        val editor = prefs.edit().remove(storageKey)
        if (ownerId == LOCAL_GUEST_OWNER_ID) editor.remove("k_" + providerId)
        editor.commit()
    }

    /**
     * Persist a per-owner migration guard when multiple legacy provider profiles map to
     * the same name-derived credential slot. This flag survives app restarts and vault
     * key rotations so one profile cannot silently inherit another profile's old secret.
     */
    fun markLegacyCredentialAmbiguous(providerId: String): Boolean = synchronized(vaultLock) {
        val flagKey = legacyCollisionStorageKey(providerId) ?: return@synchronized false
        prefs.edit().putBoolean(flagKey, true).commit()
    }

    fun isLegacyCredentialAmbiguous(providerId: String): Boolean = synchronized(vaultLock) {
        val flagKey = legacyCollisionStorageKey(providerId) ?: return@synchronized false
        prefs.getBoolean(flagKey, false)
    }

    fun clearLegacyCredentialAmbiguous(providerId: String): Boolean = synchronized(vaultLock) {
        val flagKey = legacyCollisionStorageKey(providerId) ?: return@synchronized false
        prefs.edit().remove(flagKey).commit()
    }

    private fun legacyCollisionStorageKey(providerId: String): String? {
        if (!PROVIDER_ID_PATTERN.matches(providerId)) return null
        return "legacy_collision_" + ownerNamespace + "_" + providerId
    }

    fun getMaskedHint(providerId: String): String {
        val value = getKey(providerId) ?: return "No key saved"
        return if (value.length <= 6) "••••••" else value.take(4) + "••••" + value.takeLast(3)
    }

    private companion object {
        const val MAX_PROVIDER_KEY_CHARS = 8_192
        private const val LOCAL_GUEST_OWNER_ID = "local_guest"
        private val KEY_ALIAS_PATTERN = Regex("[A-Za-z0-9_-]{1,120}")
        private const val LEGACY_GUEST_KEY_ALIAS = "forge_studio_vault_key"
        private const val GCM_IV_BYTES = 12
        private const val GCM_TAG_BYTES = 16
        private const val MAX_PROVIDER_KEY_BYTES = MAX_PROVIDER_KEY_CHARS * 4
        private const val MAX_ENCRYPTED_VALUE_BYTES =
            MAX_PROVIDER_KEY_BYTES + GCM_IV_BYTES + GCM_TAG_BYTES
        private const val MAX_ENCODED_VALUE_CHARS =
            ((MAX_ENCRYPTED_VALUE_BYTES + 2) / 3) * 4
        private const val MAX_CACHED_SECRET_KEYS = 8
        private val PROVIDER_ID_PATTERN = Regex("[a-z0-9_]{1,120}")
        private val vaultLock = Any()
        private val cachedSecretKeys = LinkedHashMap<String, SecretKey>(16, 0.75f, true)
    }
}
