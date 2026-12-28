package com.noctuasilens.autenticador.data.storage

import android.content.Context
import com.noctuasilens.autenticador.domain.model.OtpEntry
import com.noctuasilens.autenticador.domain.model.PulsoVaultSnapshot
import com.noctuasilens.core.crypto.AesGcmCipher
import com.noctuasilens.core.crypto.AndroidKeyStoreProvider
import com.noctuasilens.core.crypto.CryptoWipe
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File

/**
 * Atomic, encrypted on-disk vault repository inside `filesDir`.
 *
 * Uses a hardware/OS-backed AES-256-GCM key (`AndroidKeyStore`) with explicit AAD binding
 * and atomic temp-file swap to prevent torn writes.
 */
class EncryptedOtpVaultRepository(context: Context) {

    private val vaultFile = File(context.filesDir, VAULT_FILE_NAME)
    private val tempFile = File(context.filesDir, "$VAULT_FILE_NAME.tmp")
    private val lock = Any()

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    fun loadEntries(): List<OtpEntry> = synchronized(lock) {
        if (!vaultFile.exists() || vaultFile.length() == 0L) {
            return emptyList()
        }
        val key = AndroidKeyStoreProvider.getOrCreateAesKey(KEY_ALIAS)
        val envelope = vaultFile.readBytes()
        val plaintext = AesGcmCipher.decrypt(envelope, key, VAULT_AAD)
        CryptoWipe.useAndWipe(plaintext) { bytes ->
            val snapshot = json.decodeFromString<PulsoVaultSnapshot>(String(bytes, Charsets.UTF_8))
            snapshot.entries
        }
    }

    fun saveEntries(entries: List<OtpEntry>) = synchronized(lock) {
        val snapshot = PulsoVaultSnapshot(version = 1, entries = entries)
        val encoded = json.encodeToString(snapshot).toByteArray(Charsets.UTF_8)
        val key = AndroidKeyStoreProvider.getOrCreateAesKey(KEY_ALIAS)
        val envelope = CryptoWipe.useAndWipe(encoded) { bytes ->
            AesGcmCipher.encrypt(bytes, key, VAULT_AAD)
        }

        val parent = vaultFile.parentFile
        if (parent != null && !parent.exists()) {
            parent.mkdirs()
        }
        tempFile.writeBytes(envelope)
        if (!tempFile.renameTo(vaultFile)) {
            tempFile.copyTo(vaultFile, overwrite = true)
            tempFile.delete()
        }
    }

    companion object {
        const val KEY_ALIAS = "pulso_vault_master_v1"
        const val VAULT_FILE_NAME = "pulso_vault.enc"
        val VAULT_AAD: ByteArray =
            "com.noctuasilens.autenticador:vault:v1".toByteArray(Charsets.UTF_8)
    }
}
