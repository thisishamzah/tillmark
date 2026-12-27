package com.tillmark.app.data

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import java.io.File
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** Turns the key into bytes that are safe to store, and back. */
interface Lock {
    fun close(text: String): ByteArray
    fun open(bytes: ByteArray): String
}

/**
 * The person's own Claude API key. It is encrypted, and it sits in a folder that Android leaves
 * out of cloud backups and phone transfers. The app's own backup file does not hold it either.
 */
class ApiKeyStore(context: Context, var lock: Lock = PhoneLock()) {
    private val file = File(context.noBackupFilesDir, "claude-key")
    private val ending = MutableStateFlow(read()?.let(::endOf))

    /** The last few characters, enough to tell keys apart, or null when there is no key. */
    val savedEnding: StateFlow<String?> = ending

    /** Null when no key was saved, or when this phone can no longer unlock it. */
    fun read(): String? = if (file.exists()) runCatching { lock.open(file.readBytes()) }.getOrNull() else null

    fun save(key: String) {
        file.writeBytes(lock.close(key))
        ending.value = endOf(key)
    }

    fun remove() {
        file.delete()
        ending.value = null
    }

    private fun endOf(key: String) = key.takeLast(4)
}

/** Encrypts with a secret that the phone's own key store never gives out, even to this app. */
class PhoneLock : Lock {
    override fun close(text: String): ByteArray {
        val cipher = Cipher.getInstance(TRANSFORMATION).apply { init(Cipher.ENCRYPT_MODE, secret()) }
        return cipher.iv + cipher.doFinal(text.toByteArray())
    }

    override fun open(bytes: ByteArray): String {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.DECRYPT_MODE, secret(), GCMParameterSpec(128, bytes, 0, IV_BYTES))
        return String(cipher.doFinal(bytes, IV_BYTES, bytes.size - IV_BYTES))
    }

    private fun secret(): SecretKey {
        val store = KeyStore.getInstance(STORE).apply { load(null) }
        (store.getKey(ALIAS, null) as? SecretKey)?.let { return it }
        val purposes = KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, STORE).run {
            init(
                KeyGenParameterSpec.Builder(ALIAS, purposes)
                    .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                    .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                    .setKeySize(256)
                    .build(),
            )
            generateKey()
        }
    }

    private companion object {
        const val STORE = "AndroidKeyStore"
        const val ALIAS = "claude-key"
        const val TRANSFORMATION = "AES/GCM/NoPadding"
        const val IV_BYTES = 12
    }
}
