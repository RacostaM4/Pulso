package com.noctuasilens.autenticador.data.storage

import android.content.Context
import androidx.core.util.AtomicFile
import com.noctuasilens.autenticador.domain.model.OtpEntry
import com.noctuasilens.autenticador.domain.model.PulsoVaultSnapshot
import com.noctuasilens.core.crypto.AesGcmCipher
import com.noctuasilens.core.crypto.AndroidKeyStoreProvider
import com.noctuasilens.core.crypto.CryptoWipe
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.io.FileOutputStream

/**
 * Atomic, encrypted on-disk vault repository inside `filesDir`.
 *
 * Uses a hardware/OS-backed AES-256-GCM key (`AndroidKeyStore`) with explicit AAD binding
 * and [AtomicFile] writes to prevent torn writes and fail closed on corruption.
 */
class EncryptedOtpVaultRepository(context: Context) {

    private val vaultFile = File(context.filesDir, VAULT_FILE_NAME)
    private val atomicFile = AtomicFile(vaultFile)
    private val lock = Any()

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    fun loadEntries(): List<OtpEntry> = synchronized(lock) {
        val backupFile = File("${vaultFile.path}.bak")
        if (!vaultFile.exists() && !backupFile.exists()) {
            return emptyList()
        }
        val envelope = atomicFile.readFully()
        if (envelope.isEmpty()) {
            throw IllegalStateException("Encrypted vault file is empty or corrupted")
        }
        val key = AndroidKeyStoreProvider.getOrCreateAesKey(KEY_ALIAS)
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
        var stream: FileOutputStream? = null
        try {
            stream = atomicFile.startWrite()
            stream.write(envelope)
            atomicFile.finishWrite(stream)
        } catch (err: Exception) {
            if (stream != null) {
                atomicFile.failWrite(stream)
            }
            throw err
        }
    }

    companion object {
        const val KEY_ALIAS = "pulso_vault_master_v1"
        const val VAULT_FILE_NAME = "pulso_vault.enc"
        val VAULT_AAD: ByteArray =
            "com.noctuasilens.autenticador:vault:v1".toByteArray(Charsets.UTF_8)
    }
}
