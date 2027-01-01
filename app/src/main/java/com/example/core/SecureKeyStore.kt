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
 * Local device-only API key vault encrypted with Android Keystore AES-256-GCM.
 * Raw API keys for optional third-party providers never leave the device and are
 * never written to Firestore or included in cloud backups.
 *
 * Hardening:
 * - Uses synchronous `.commit()` so write/delete failures are never silently dropped.
 * - Supports versioned vault key rotation (`rotateKey()`) with rollback on failure.
 * - Gracefully handles Keystore loss/backup restore without leaving wedged cached keys.
 */
class SecureKeyStore(
    context: Context,
    private val keyProvider: VaultKeyProvider = AndroidKeystoreVaultKeyProvider()
) {
    interface VaultKeyProvider {
        fun getOrCreateKey(alias: String): SecretKey
        fun getExistingKey(alias: String): SecretKey?
        fun deleteKey(alias: String)
    }

    class AndroidKeystoreVaultKeyProvider : VaultKeyProvider {
        override fun getOrCreateKey(alias: String): SecretKey {
            getExistingKey(alias)?.let { return it }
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

        override fun getExistingKey(alias: String): SecretKey? {
            val keyStore = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
            return keyStore.getKey(alias, null) as? SecretKey
        }

        override fun deleteKey(alias: String) {
            runCatching {
                val keyStore = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
                if (keyStore.containsAlias(alias)) keyStore.deleteEntry(alias)
            }
        }
    }

    private val prefs = context.getSharedPreferences("forge_key_vault", Context.MODE_PRIVATE)
    private val activeAliasPref = "__vault_active_alias__"
    private val defaultAlias = "forge_studio_vault_key"
    private val keyPrefix = "k_"
    private val vaultLock = Any()

    @Volatile
    private var cachedAlias: String? = null
    @Volatile
    private var cachedSecretKey: SecretKey? = null

    fun activeKeyAlias(): String = synchronized(vaultLock) {
        prefs.getString(activeAliasPref, null)?.takeIf { it.isNotBlank() } ?: defaultAlias
    }

    private fun getOrCreateSecretKey(alias: String = activeKeyAlias()): SecretKey {
        if (cachedAlias == alias) cachedSecretKey?.let { return it }
        synchronized(vaultLock) {
            if (cachedAlias == alias) cachedSecretKey?.let { return it }
            val key = keyProvider.getOrCreateKey(alias)
            cachedAlias = alias
            cachedSecretKey = key
            return key
        }
    }

    private fun encryptWithKey(key: SecretKey, plain: String): String {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key)
        val iv = cipher.iv
        val encrypted = cipher.doFinal(plain.trim().toByteArray(Charsets.UTF_8))
        val combined = ByteArray(iv.size + encrypted.size)
        System.arraycopy(iv, 0, combined, 0, iv.size)
        System.arraycopy(encrypted, 0, combined, iv.size, encrypted.size)
        return Base64.encodeToString(combined, Base64.NO_WRAP)
    }

    private fun decryptWithKey(key: SecretKey, encoded: String): String? {
        val combined = Base64.decode(encoded, Base64.NO_WRAP)
        if (combined.size <= 12) return null
        val iv = combined.copyOfRange(0, 12)
        val cipherText = combined.copyOfRange(12, combined.size)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, iv))
        return String(cipher.doFinal(cipherText), Charsets.UTF_8)
    }

    fun saveKey(providerId: String, rawKey: String): Boolean = synchronized(vaultLock) {
        if (providerId.isBlank()) return false
        return try {
            if (rawKey.isBlank()) {
                return removeKey(providerId)
            }
            val encoded = encryptWithKey(getOrCreateSecretKey(), rawKey)
            prefs.edit().putString("$keyPrefix$providerId", encoded).commit()
        } catch (e: Exception) {
            // Invalidate cached key handle in case the Keystore entry was invalidated/wiped
            cachedSecretKey = null
            cachedAlias = null
            Log.e("SecureKeyStore", "Failed to encrypt key for $providerId", e)
            false
        }
    }

    fun getKey(providerId: String): String? = synchronized(vaultLock) {
        if (providerId.isBlank()) return null
        return try {
            val encoded = prefs.getString("$keyPrefix$providerId", null) ?: return null
            decryptWithKey(getOrCreateSecretKey(), encoded)
        } catch (e: Exception) {
            cachedSecretKey = null
            cachedAlias = null
            Log.e("SecureKeyStore", "Failed to decrypt key for $providerId", e)
            null
        }
    }

    /**
     * Deletes a stored key synchronously. Returns `false` if storage refused to commit deletion.
     */
    fun removeKey(providerId: String): Boolean = synchronized(vaultLock) {
        if (providerId.isBlank()) return false
        return try {
            prefs.edit().remove("$keyPrefix$providerId").commit()
        } catch (e: Exception) {
            Log.e("SecureKeyStore", "Failed to remove key for $providerId", e)
            false
        }
    }

    /**
     * Removes any undecryptable/orphaned vault entries left behind after a backup restore or
     * Keystore reset. Returns the count of evicted entries.
     */
    fun purgeUnreadableEntries(): Int = synchronized(vaultLock) {
        val entries = prefs.all.filterKeys { it.startsWith(keyPrefix) }
        if (entries.isEmpty()) return 0
        // Bail out cleanly on transient Keystore unavailability instead of wiping all user secrets.
        val key = runCatching { getOrCreateSecretKey() }.getOrNull() ?: return 0
        val editor = prefs.edit()
        var evicted = 0
        for ((prefKey, value) in entries) {
            val encoded = value as? String
            val readable = if (encoded == null) {
                false
            } else {
                runCatching { decryptWithKey(key, encoded) != null }.getOrElse { false }
            }
            if (!readable) {
                editor.remove(prefKey)
                evicted++
            }
        }
        return if (evicted > 0 && editor.commit()) evicted else 0
    }

    /**
     * Rotates the vault encryption key atomically:
     * 1. Generates a fresh AES-256-GCM key under a new alias.
     * 2. Re-encrypts every readable secret with the new key.
     * 3. Commits all re-encrypted entries + the new active alias together.
     * 4. Deletes the previous Keystore alias only after the commit succeeds.
     * On any failure (or if existing secrets exist without a retrievable old key),
     * leaves the existing active alias and ciphertext untouched.
     */
    fun rotateKey(newAlias: String = "${defaultAlias}_${System.currentTimeMillis()}"): Boolean =
        synchronized(vaultLock) {
            val oldAlias = activeKeyAlias()
            if (newAlias.isBlank() || newAlias == oldAlias) return false
            return try {
                val existingEntries = prefs.all.filterKeys { it.startsWith(keyPrefix) }
                val oldKey = keyProvider.getExistingKey(oldAlias)
                if (oldKey == null && existingEntries.isNotEmpty()) {
                    Log.w("SecureKeyStore", "Skipping key rotation: existing key unavailable while secrets are present.")
                    return false
                }
                val newKey = keyProvider.getOrCreateKey(newAlias)
                val editor = prefs.edit()
                var reEncrypted = 0
                for ((prefKey, rawVal) in existingEntries) {
                    val encoded = rawVal as? String ?: continue
                    val plain = if (oldKey != null) {
                        runCatching { decryptWithKey(oldKey, encoded) }.getOrNull()
                    } else null
                    if (plain != null) {
                        editor.putString(prefKey, encryptWithKey(newKey, plain))
                        reEncrypted++
                    } else {
                        // Drop unreadable restored/corrupted entries rather than failing rotation
                        editor.remove(prefKey)
                    }
                }
                editor.putString(activeAliasPref, newAlias)
                val committed = editor.commit()
                if (!committed) {
                    keyProvider.deleteKey(newAlias)
                    return false
                }
                cachedAlias = newAlias
                cachedSecretKey = newKey
                keyProvider.deleteKey(oldAlias)
                Log.i("SecureKeyStore", "Vault key rotated cleanly ($reEncrypted entries re-encrypted).")
                true
            } catch (e: Exception) {
                runCatching { keyProvider.deleteKey(newAlias) }
                Log.e("SecureKeyStore", "Vault key rotation failed; previous key preserved", e)
                false
            }
        }

    /**
     * Non-destructive snapshot of encrypted vault health (never reveals or deletes secrets).
     */
    data class VaultHealthSummary(
        val activeAlias: String,
        val totalEntries: Int,
        val readableEntries: Int,
        val unreadableEntries: Int,
        val keyAvailable: Boolean
    )

    fun inspectVaultHealth(): VaultHealthSummary = synchronized(vaultLock) {
        val alias = activeKeyAlias()
        val entries = prefs.all.filterKeys { it.startsWith(keyPrefix) }
        if (entries.isEmpty()) {
            return VaultHealthSummary(
                activeAlias = alias,
                totalEntries = 0,
                readableEntries = 0,
                unreadableEntries = 0,
                keyAvailable = runCatching { keyProvider.getExistingKey(alias) != null }.getOrDefault(false)
            )
        }
        val key = runCatching { keyProvider.getExistingKey(alias) }.getOrNull()
        if (key == null) {
            return VaultHealthSummary(
                activeAlias = alias,
                totalEntries = entries.size,
                readableEntries = 0,
                unreadableEntries = entries.size,
                keyAvailable = false
            )
        }
        var readable = 0
        var unreadable = 0
        for ((_, rawVal) in entries) {
            val encoded = rawVal as? String
            val ok = encoded != null && runCatching { decryptWithKey(key, encoded) != null }.getOrDefault(false)
            if (ok) readable++ else unreadable++
        }
        VaultHealthSummary(
            activeAlias = alias,
            totalEntries = entries.size,
            readableEntries = readable,
            unreadableEntries = unreadable,
            keyAvailable = true
        )
    }

    fun getMaskedHint(providerId: String): String {
        val value = getKey(providerId) ?: return "No key saved"
        return if (value.length <= 6) "••••••" else "${value.take(4)}••••${value.takeLast(3)}"
    }
}
