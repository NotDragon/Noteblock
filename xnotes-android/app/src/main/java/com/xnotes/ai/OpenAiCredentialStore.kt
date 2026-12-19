package com.xnotes.ai

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.AtomicFile
import java.io.File
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/** Stores the API key encrypted by an Android Keystore AES key in the device's no-backup area. */
class OpenAiCredentialStore(directory: File) {
    init { directory.mkdirs() }

    private val file = AtomicFile(File(directory, "openai-api-key.bin"))

    fun hasKey(): Boolean = file.baseFile.exists()

    @Synchronized
    fun save(apiKey: String) {
        require(apiKey.startsWith("sk-") && apiKey.length >= 20) { "Enter a valid OpenAI API key." }
        val cipher = Cipher.getInstance(TRANSFORMATION).apply { init(Cipher.ENCRYPT_MODE, getOrCreateKey()) }
        val encrypted = cipher.doFinal(apiKey.toByteArray(Charsets.UTF_8))
        val iv = cipher.iv
        var stream: java.io.FileOutputStream? = null
        try {
            stream = file.startWrite()
            stream.write(byteArrayOf(iv.size.toByte()))
            stream.write(iv)
            stream.write(encrypted)
            file.finishWrite(stream)
            stream = null
        } catch (failure: Throwable) {
            stream?.let(file::failWrite)
            throw failure
        }
    }

    @Synchronized
    fun load(): String? {
        if (!hasKey()) return null
        file.openRead().use { input ->
            val blob = input.readBytes()
            require(blob.isNotEmpty()) { "The saved OpenAI key is unreadable. Please enter it again." }
            val ivSize = blob[0].toInt() and 0xff
            require(ivSize in 12..16 && blob.size > ivSize + 1) { "The saved OpenAI key is unreadable. Please enter it again." }
            val iv = blob.copyOfRange(1, 1 + ivSize)
            val ciphertext = blob.copyOfRange(1 + ivSize, blob.size)
            val cipher = Cipher.getInstance(TRANSFORMATION).apply {
                init(Cipher.DECRYPT_MODE, getOrCreateKey(), GCMParameterSpec(128, iv))
            }
            return cipher.doFinal(ciphertext).toString(Charsets.UTF_8)
        }
    }

    @Synchronized
    fun clear() {
        file.delete()
    }

    private fun getOrCreateKey(): SecretKey {
        val store = KeyStore.getInstance(ANDROID_KEY_STORE).apply { load(null) }
        (store.getKey(KEY_ALIAS, null) as? SecretKey)?.let { return it }
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEY_STORE)
        generator.init(
            KeyGenParameterSpec.Builder(
                KEY_ALIAS,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
            ).setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setRandomizedEncryptionRequired(true)
                .build(),
        )
        return generator.generateKey()
    }

    companion object {
        private const val ANDROID_KEY_STORE = "AndroidKeyStore"
        private const val KEY_ALIAS = "com.xnotes.openai.api-key.v1"
        private const val TRANSFORMATION = "AES/GCM/NoPadding"
    }
}
