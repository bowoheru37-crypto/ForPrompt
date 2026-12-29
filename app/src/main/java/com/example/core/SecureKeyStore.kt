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
 * never written to Firestore.
 */
class SecureKeyStore(context: Context) {
    private val prefs = context.getSharedPreferences("forge_key_vault", Context.MODE_PRIVATE)
    private val keyAlias = "forge_studio_vault_key"
    private val vaultLock = Any()

    @Volatile
    private var cachedSecretKey: SecretKey? = null

    private fun getOrCreateSecretKey(): SecretKey {
        cachedSecretKey?.let { return it }
        synchronized(vaultLock) {
            cachedSecretKey?.let { return it }
            val keyStore = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
            val existing = keyStore.getKey(keyAlias, null) as? SecretKey
            if (existing != null) {
                cachedSecretKey = existing
                return existing
            }
            val keyGen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
            val spec = KeyGenParameterSpec.Builder(
                keyAlias,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build()
            keyGen.init(spec)
            val created = keyGen.generateKey()
            cachedSecretKey = created
            return created
        }
    }

    fun saveKey(providerId: String, rawKey: String): Boolean = synchronized(vaultLock) {
        if (providerId.isBlank()) return@synchronized false
        try {
            if (rawKey.isBlank()) {
                prefs.edit().remove("k_$providerId").apply()
                return@synchronized true
            }
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.ENCRYPT_MODE, getOrCreateSecretKey())
            val iv = cipher.iv
            val encrypted = cipher.doFinal(rawKey.trim().toByteArray(Charsets.UTF_8))
            val combined = ByteArray(iv.size + encrypted.size)
            System.arraycopy(iv, 0, combined, 0, iv.size)
            System.arraycopy(encrypted, 0, combined, iv.size, encrypted.size)
            val encoded = Base64.encodeToString(combined, Base64.NO_WRAP)
            prefs.edit().putString("k_$providerId", encoded).apply()
            true
        } catch (error: Exception) {
            // Never log exception messages or stack traces from cryptographic operations.
            Log.e("SecureKeyStore", "Provider key encryption failed (${error.javaClass.simpleName}).")
            false
        }
    }

    fun getKey(providerId: String): String? = synchronized(vaultLock) {
        if (providerId.isBlank()) return@synchronized null
        try {
            val encoded = prefs.getString("k_$providerId", null) ?: return@synchronized null
            val combined = Base64.decode(encoded, Base64.NO_WRAP)
            if (combined.size <= 12) return@synchronized null
            val iv = combined.copyOfRange(0, 12)
            val cipherText = combined.copyOfRange(12, combined.size)
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, getOrCreateSecretKey(), GCMParameterSpec(128, iv))
            String(cipher.doFinal(cipherText), Charsets.UTF_8)
        } catch (error: Exception) {
            // Never log exception messages or stack traces from cryptographic operations.
            Log.e("SecureKeyStore", "Provider key decryption failed (${error.javaClass.simpleName}).")
            null
        }
    }

    fun removeKey(providerId: String) = synchronized(vaultLock) {
        if (providerId.isBlank()) return@synchronized
        prefs.edit().remove("k_$providerId").apply()
    }

    fun getMaskedHint(providerId: String): String {
        val value = getKey(providerId) ?: return "No key saved"
        return if (value.length <= 6) "••••••" else "${value.take(4)}••••${value.takeLast(3)}"
    }
}
