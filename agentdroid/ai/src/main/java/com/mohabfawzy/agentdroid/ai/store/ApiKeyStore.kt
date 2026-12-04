package com.mohabfawzy.agentdroid.ai.store

import android.content.Context
import android.content.SharedPreferences
import android.util.Base64
import com.mohabfawzy.agentdroid.core.AgentdroidStorage
import javax.crypto.AEADBadTagException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** What [ApiKeyStore.read] found. [Found] hides the key from `toString()`. */
sealed interface KeyRead {
    /** No key is stored (or the stored one could never be decrypted again and was cleared). */
    data object None : KeyRead

    /** A key is stored but cannot be read right now (for example the device is locked). It is kept; try again. */
    data object Locked : KeyRead

    class Found(val key: String) : KeyRead {
        override fun equals(other: Any?) = other is Found && other.key == key
        override fun hashCode() = key.hashCode()
        override fun toString() = "KeyRead.Found(redacted)"
    }
}

/** What [ApiKeyStore.save] did. */
sealed interface SaveResult {
    data object Saved : SaveResult

    /** The text is not a plausible key: wrong length or any character outside printable ASCII. */
    data object NotAValidKey : SaveResult

    /** Encryption or the write failed; the previous key, if any, is untouched. */
    data object WriteFailed : SaveResult
}

/**
 * Holds the owner's API key, encrypted with [cipher], in [prefs] (`agentdroid_secrets`).
 * Nothing in here logs, and no failure text ever leaves it: results carry no message.
 */
class ApiKeyStore(private val prefs: SharedPreferences, private val cipher: SecretCipher) {
    private val _hasKey = MutableStateFlow(prefs.contains(KEY))
    val hasKey: StateFlow<Boolean> = _hasKey.asStateFlow()

    /**
     * Decrypts the stored key. Only a key that can never be decrypted again (the Keystore key
     * is gone or invalidated, the tag check fails, or the stored text is corrupt) is cleared.
     * Any other failure is [KeyRead.Locked] and keeps the ciphertext.
     */
    @Synchronized
    fun read(): KeyRead {
        val stored = prefs.getString(KEY, null) ?: return KeyRead.None
        val blob = try {
            Base64.decode(stored, Base64.NO_WRAP)
        } catch (_: IllegalArgumentException) {
            return clearUnreadable()
        }
        return try {
            val plain = cipher.decrypt(blob)
            try {
                KeyRead.Found(plain.decodeToString())
            } finally {
                plain.fill(0)
            }
        } catch (e: Exception) {
            if (e.isPermanent()) clearUnreadable() else KeyRead.Locked
        }
    }

    /** Trims, then stores [raw] only if it is 20..400 printable-ASCII characters (0x21..0x7E). */
    @Synchronized
    fun save(raw: String): SaveResult {
        val key = raw.trim()
        if (key.length !in MIN_LENGTH..MAX_LENGTH || key.any { it !in PRINTABLE }) {
            return SaveResult.NotAValidKey
        }
        val plain = key.encodeToByteArray()
        val encoded = try {
            Base64.encodeToString(cipher.encrypt(plain), Base64.NO_WRAP)
        } catch (_: Exception) {
            // Keep the old ciphertext and its wrapping key: a failed save changes nothing.
            return SaveResult.WriteFailed
        } finally {
            plain.fill(0)
        }
        if (!prefs.edit().putString(KEY, encoded).commit()) return SaveResult.WriteFailed
        _hasKey.value = true
        return SaveResult.Saved
    }

    /**
     * Deletes the stored key and its Keystore wrapping key. Returns false, changing nothing,
     * when the write failed: the key is then still stored and [hasKey] stays true.
     */
    @Synchronized
    fun remove(): Boolean {
        if (!prefs.edit().remove(KEY).commit()) return false
        cipher.discardKey()
        _hasKey.value = false
        return true
    }

    /** The last four characters of the stored key, or null when none can be read now. */
    fun lastFour(): String? = (read() as? KeyRead.Found)?.key?.takeLast(4)

    private fun clearUnreadable(): KeyRead {
        remove()
        return KeyRead.None
    }

    private fun Exception.isPermanent() =
        this is android.security.keystore.KeyPermanentlyInvalidatedException ||
            this is AEADBadTagException ||
            this is KeyMissingException

    companion object {
        private const val KEY = "api_key_v1"
        private const val MIN_LENGTH = 20
        private const val MAX_LENGTH = 400
        private val PRINTABLE = '\u0021'..'\u007e'

        /**
         * Make one instance per process ([hasKey] is per instance). The constructor, [read],
         * [save], [remove] and [lastFour] do disk and Keystore work: call them off the main thread.
         */
        fun create(context: Context): ApiKeyStore = create(context, KeystoreSecretCipher())

        /** Tests pass a fake [cipher]: the Keystore does not exist under Robolectric. */
        internal fun create(context: Context, cipher: SecretCipher): ApiKeyStore =
            ApiKeyStore(
                context.getSharedPreferences(AgentdroidStorage.SECRETS_PREFS, Context.MODE_PRIVATE),
                cipher,
            )
    }
}
