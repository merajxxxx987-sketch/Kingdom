package com.kingdom.browser.vault

import android.content.Context
import android.net.Uri
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.OutputStream
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.CipherInputStream
import javax.crypto.CipherOutputStream
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import java.io.File
import java.util.UUID

data class VaultEntry(
    val id: String,
    val displayName: String,
    val mimeType: String,
    val sizeBytes: Long,
    val createdAt: Long
)

/**
 * App-private AES-256-GCM vault. Filenames and MIME metadata are encrypted in each
 * payload; only random IDs are visible in the vault directory. Import is streamed
 * directly into encryption. Export authenticates into private cache before copying.
 */
class EncryptedVaultStore(context: Context) {
    private val appContext = context.applicationContext
    private val directory = File(appContext.filesDir, "encrypted_vault")
    private val indexFile = File(directory, "index.kvi")
    private val keyAlias = "kingdom_vault_aes_v1"

    companion object {
        const val MAX_ITEM_BYTES = 512L * 1024L * 1024L
        private const val MAGIC = 0x4B564C54 // KVLT
        private const val INDEX_MAGIC = 0x4B564958 // KVIX
        private const val IV_BYTES = 12
        private const val TAG_BITS = 128
        private const val MAX_NAME_CHARS = 240
        private const val MAX_MIME_CHARS = 160
        private const val MAX_INDEX_BYTES = 1_048_576
        private const val BUFFER_BYTES = 32 * 1024
    }

    fun list(): List<VaultEntry> {
        if (!indexFile.isFile) return emptyList()
        return readIndex().sortedByDescending { it.createdAt }
    }

    fun importUri(uri: Uri): VaultEntry {
        directory.mkdirs()
        val name = safeDisplayName(uri.lastPathSegment ?: "Protected file")
        val mime = appContext.contentResolver.getType(uri)
            ?.take(MAX_MIME_CHARS)
            ?.takeIf { it.isNotBlank() } ?: "application/octet-stream"
        val id = UUID.randomUUID().toString()
        val target = File(directory, "$id.kve")
        val temporary = File(directory, "$id.tmp")
        var copied = 0L
        try {
            val key = getOrCreateKey()
            val cipher = newCipher(Cipher.ENCRYPT_MODE, key)
            BufferedOutputStream(temporary.outputStream()).use { raw ->
                val header = DataOutputStream(raw)
                header.writeInt(MAGIC)
                header.writeByte(cipher.iv.size)
                header.write(cipher.iv)
                header.flush()
                CipherOutputStream(raw, cipher).use { encrypted ->
                    val data = DataOutputStream(encrypted)
                    data.writeUTF(name)
                    data.writeUTF(mime)
                    data.flush()
                    appContext.contentResolver.openInputStream(uri)?.use { input ->
                        val buffer = ByteArray(BUFFER_BYTES)
                        while (true) {
                            val count = input.read(buffer)
                            if (count < 0) break
                            copied += count
                            require(copied <= MAX_ITEM_BYTES) { "File exceeds the 512 MB vault limit" }
                            encrypted.write(buffer, 0, count)
                        }
                    } ?: error("Selected file could not be opened")
                }
            }
            check(temporary.renameTo(target)) { "Could not finalize encrypted vault file" }
            val entry = VaultEntry(id, name, mime, copied, System.currentTimeMillis())
            val updated = readIndex().filterNot { it.id == id } + entry
            writeIndex(updated)
            return entry
        } catch (error: Exception) {
            temporary.delete()
            target.delete()
            throw error
        }
    }

    fun exportTo(id: String, destination: Uri) {
        val entry = readIndex().firstOrNull { it.id == id } ?: error("Vault item not found")
        val encryptedFile = encryptedFile(id)
        require(entry.displayName.isNotBlank())
        // GCM may emit plaintext before its final authentication tag is checked.
        // Decrypt to app-private cache first; expose bytes only after EOF verifies the tag.
        val temporary = File(appContext.cacheDir, "vault-export-$id.tmp")
        try {
            temporary.outputStream().use { privateOutput -> decryptPayload(encryptedFile, privateOutput) }
            temporary.inputStream().use { input ->
                appContext.contentResolver.openOutputStream(destination, "w")?.use { output ->
                    input.copyTo(output, BUFFER_BYTES)
                } ?: error("Destination could not be opened")
            }
        } finally {
            temporary.delete()
        }
    }

    fun delete(id: String): Boolean {
        val entries = readIndex()
        if (entries.none { it.id == id }) return false
        val file = encryptedFile(id)
        require(file.canonicalFile.parentFile == directory.canonicalFile) { "Invalid vault path" }
        // Commit the encrypted index first so a failed index write cannot leave a
        // visible entry pointing at a file that was already deleted.
        writeIndex(entries.filterNot { it.id == id })
        return file.delete()
    }

    private fun decryptPayload(file: File, output: OutputStream) {
        DataInputStream(BufferedInputStream(file.inputStream())).use { raw ->
            require(raw.readInt() == MAGIC) { "Invalid vault file" }
            val ivLength = raw.readUnsignedByte()
            require(ivLength == IV_BYTES) { "Invalid vault header" }
            val iv = ByteArray(ivLength)
            raw.readFully(iv)
            val cipher = newCipher(Cipher.DECRYPT_MODE, getOrCreateKey(), iv)
            CipherInputStream(raw, cipher).use { decrypted ->
                val data = DataInputStream(decrypted)
                data.readUTF() // encrypted display name
                data.readUTF() // encrypted MIME type
                val buffer = ByteArray(BUFFER_BYTES)
                while (true) {
                    val count = decrypted.read(buffer)
                    if (count < 0) break
                    output.write(buffer, 0, count)
                }
                output.flush()
            }
        }
    }

    private fun readIndex(): List<VaultEntry> {
        if (!indexFile.isFile) return emptyList()
        require(indexFile.length() <= MAX_INDEX_BYTES) { "Vault index is too large" }
        return try {
            DataInputStream(BufferedInputStream(indexFile.inputStream())).use { raw ->
                require(raw.readInt() == INDEX_MAGIC) { "Invalid vault index" }
                val ivSize = raw.readUnsignedByte()
                require(ivSize == IV_BYTES) { "Invalid vault index header" }
                val iv = ByteArray(ivSize)
                raw.readFully(iv)
                val cipher = newCipher(Cipher.DECRYPT_MODE, getOrCreateKey(), iv)
                val bytes = CipherInputStream(raw, cipher).use { it.readBytes() }
                require(bytes.size <= MAX_INDEX_BYTES) { "Vault index is too large" }
                val array = JSONArray(String(bytes, Charsets.UTF_8))
                require(array.length() <= 10_000) { "Too many vault entries" }
                List(array.length()) { i ->
                    val item = array.getJSONObject(i)
                    val id = item.getString("id")
                    require(id.matches(Regex("[0-9a-fA-F-]{36}"))) { "Invalid vault ID" }
                    VaultEntry(
                        id = id,
                        displayName = safeDisplayName(item.getString("name")),
                        mimeType = item.getString("mime").take(MAX_MIME_CHARS),
                        sizeBytes = item.getLong("size").coerceAtLeast(0L),
                        createdAt = item.getLong("createdAt").coerceAtLeast(0L)
                    )
                }
            }
        } catch (error: Exception) {
            throw IllegalStateException("Vault index could not be authenticated or read", error)
        }
    }

    private fun writeIndex(entries: List<VaultEntry>) {
        require(entries.size <= 10_000) { "Too many vault entries" }
        directory.mkdirs()
        val json = JSONArray().apply {
            entries.forEach { entry ->
                put(JSONObject()
                    .put("id", entry.id)
                    .put("name", entry.displayName)
                    .put("mime", entry.mimeType)
                    .put("size", entry.sizeBytes)
                    .put("createdAt", entry.createdAt))
            }
        }.toString().toByteArray(Charsets.UTF_8)
        require(json.size <= MAX_INDEX_BYTES) { "Vault index is too large" }
        val cipher = newCipher(Cipher.ENCRYPT_MODE, getOrCreateKey())
        val temporary = File(directory, "index.tmp")
        try {
            BufferedOutputStream(temporary.outputStream()).use { raw ->
                val header = DataOutputStream(raw)
                header.writeInt(INDEX_MAGIC)
                header.writeByte(cipher.iv.size)
                header.write(cipher.iv)
                header.flush()
                CipherOutputStream(raw, cipher).use { it.write(json) }
            }
            val backup = File(directory, "index.previous")
            if (indexFile.exists()) {
                if (backup.exists()) backup.delete()
                check(indexFile.renameTo(backup)) { "Could not stage vault index" }
            }
            if (!temporary.renameTo(indexFile)) {
                if (backup.exists()) backup.renameTo(indexFile)
                error("Could not save vault index")
            }
            backup.delete()
        } finally {
            temporary.delete()
        }
    }

    private fun encryptedFile(id: String): File {
        require(id.matches(Regex("[0-9a-fA-F-]{36}"))) { "Invalid vault ID" }
        val file = File(directory, "$id.kve")
        require(file.canonicalFile.parentFile == directory.canonicalFile && file.isFile) {
            "Vault file is missing"
        }
        return file
    }

    private fun getOrCreateKey(): SecretKey {
        val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (store.getKey(keyAlias, null) as? SecretKey)?.let { return it }
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        generator.init(
            KeyGenParameterSpec.Builder(
                keyAlias,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .setRandomizedEncryptionRequired(true)
                .build()
        )
        return generator.generateKey()
    }

    private fun newCipher(mode: Int, key: SecretKey, iv: ByteArray? = null): Cipher =
        Cipher.getInstance("AES/GCM/NoPadding").apply {
            if (mode == Cipher.ENCRYPT_MODE) init(mode, key)
            else init(mode, key, GCMParameterSpec(TAG_BITS, requireNotNull(iv)))
        }

    private fun safeDisplayName(raw: String): String {
        val leaf = raw.substringAfterLast('/').substringAfterLast('\\')
        val safe = leaf.filterNot { it.isISOControl() || it == '/' || it == '\\' }
            .trim().trim('.')
            .take(MAX_NAME_CHARS)
        return safe.ifBlank { "Protected file" }
    }
}
