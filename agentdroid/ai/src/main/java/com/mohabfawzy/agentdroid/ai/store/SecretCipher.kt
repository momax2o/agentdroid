package com.mohabfawzy.agentdroid.ai.store

import android.os.Build
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import java.security.GeneralSecurityException
import java.security.KeyStore
import javax.crypto.AEADBadTagException
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/** Encrypts and decrypts small secrets. Implementations throw [GeneralSecurityException] on failure. */
interface SecretCipher {
    fun encrypt(plain: ByteArray): ByteArray
    fun decrypt(blob: ByteArray): ByteArray

    /**
     * Forgets the wrapping key so the next [encrypt] makes a fresh one. Called only when no
     * ciphertext is kept. Never throws and never logs.
     */
    fun discardKey()
}

/** The Keystore no longer holds the wrapping key, so the stored blob can never be read again. */
class KeyMissingException : GeneralSecurityException()

/**
 * AES-256/GCM with a key that lives in the Android Keystore and never leaves it.
 * The blob is a 12-byte IV followed by the ciphertext and tag. No user
 * authentication is required, so the key works without a prompt; on API 28+ it is
 * unusable while the device is locked.
 */
class KeystoreSecretCipher(private val alias: String = "agentdroid_ai_key_wrap") : SecretCipher {

    override fun encrypt(plain: ByteArray): ByteArray {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, existingKey() ?: createKey())
        val encrypted = cipher.doFinal(plain)
        val iv = cipher.iv
        // A wrong-length IV would store a blob that later reads as a bad tag and wipes the key.
        check(iv != null && iv.size == IV_BYTES)
        return iv + encrypted
    }

    override fun discardKey() {
        try {
            keyStore().deleteEntry(alias)
        } catch (_: Exception) {
            // Nothing to recover: the next save or read reports its own failure.
        }
    }

    override fun decrypt(blob: ByteArray): ByteArray {
        // A blob too short to hold an IV and a tag is corrupt, the same as a failed tag check.
        if (blob.size < IV_BYTES + TAG_BYTES) throw AEADBadTagException()
        val key = existingKey() ?: throw KeyMissingException()
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(TAG_BYTES * 8, blob, 0, IV_BYTES))
        return cipher.doFinal(blob, IV_BYTES, blob.size - IV_BYTES)
    }

    private fun keyStore(): KeyStore = KeyStore.getInstance(PROVIDER).apply { load(null) }

    private fun existingKey(): SecretKey? = keyStore().getKey(alias, null) as? SecretKey

    private fun createKey(): SecretKey {
        fun generate(unlockedDeviceRequired: Boolean): SecretKey {
            val spec = KeyGenParameterSpec.Builder(
                alias,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .setUserAuthenticationRequired(false)
                .apply {
                    if (unlockedDeviceRequired && Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                        setUnlockedDeviceRequired(true)
                    }
                }
                .build()
            return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, PROVIDER)
                .apply { init(spec) }
                .generateKey()
        }
        return try {
            generate(unlockedDeviceRequired = true)
        } catch (_: Exception) {
            generate(unlockedDeviceRequired = false)
        }
    }

    private companion object {
        const val PROVIDER = "AndroidKeyStore"
        const val TRANSFORMATION = "AES/GCM/NoPadding"
        const val IV_BYTES = 12
        const val TAG_BYTES = 16
    }
}
