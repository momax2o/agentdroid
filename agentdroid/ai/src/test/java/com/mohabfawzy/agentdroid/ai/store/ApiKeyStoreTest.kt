package com.mohabfawzy.agentdroid.ai.store

import android.content.Context
import android.content.SharedPreferences
import androidx.test.core.app.ApplicationProvider
import com.mohabfawzy.agentdroid.core.AgentdroidStorage
import java.security.GeneralSecurityException
import java.security.InvalidKeyException
import javax.crypto.AEADBadTagException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class ApiKeyStoreTest {
    private lateinit var context: Context
    private lateinit var prefs: SharedPreferences

    /** XORs with a fixed byte, so the stored bytes differ from the plain text. */
    private class FakeCipher : SecretCipher {
        override fun encrypt(plain: ByteArray) = plain.map { (it.toInt() xor 0x5A).toByte() }.toByteArray()
        override fun decrypt(blob: ByteArray) = blob.map { (it.toInt() xor 0x5A).toByte() }.toByteArray()
    }

    /** Encrypts like [FakeCipher] and throws [failure] on every decrypt. */
    private class ThrowingCipher(private val failure: Exception) : SecretCipher {
        override fun encrypt(plain: ByteArray) = FakeCipher().encrypt(plain)
        override fun decrypt(blob: ByteArray): ByteArray = throw failure
    }

    private val validKey = "test-key-not-real-0123"

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        prefs = context.getSharedPreferences("test_secrets_${System.nanoTime()}", Context.MODE_PRIVATE)
    }

    private fun storeWith(cipher: SecretCipher) = ApiKeyStore(prefs, cipher)

    @Test
    fun savesAndReadsBack() {
        val store = storeWith(FakeCipher())
        assertEquals(SaveResult.Saved, store.save(validKey))
        assertEquals(KeyRead.Found(validKey), store.read())
        assertEquals("0123", store.lastFour())
        assertTrue(store.hasKey.value)
    }

    @Test
    fun trimsSurroundingWhitespaceBeforeSaving() {
        val store = storeWith(FakeCipher())
        assertEquals(SaveResult.Saved, store.save("  $validKey\n"))
        assertEquals(KeyRead.Found(validKey), store.read())
    }

    @Test
    fun storedValueIsNotPlaintext() {
        val store = storeWith(FakeCipher())
        store.save(validKey)
        val raw = prefs.all.values.joinToString("|")
        assertFalse(raw.contains("test-key-not-real"))
        assertTrue(raw.isNotEmpty())
    }

    @Test
    fun rejectsBlankShortOrSpaced() {
        val store = storeWith(FakeCipher())
        assertEquals(SaveResult.NotAValidKey, store.save(""))
        assertEquals(SaveResult.NotAValidKey, store.save("      "))
        assertEquals(SaveResult.NotAValidKey, store.save("short-fake-value"))
        assertEquals(SaveResult.NotAValidKey, store.save("test-key-not real-0123456"))
        assertEquals(SaveResult.NotAValidKey, store.save("x".repeat(401)))
        assertFalse(store.hasKey.value)
        assertTrue(prefs.all.isEmpty())
    }

    @Test
    fun acceptsLengthBounds() {
        val store = storeWith(FakeCipher())
        assertEquals(SaveResult.Saved, store.save("x".repeat(20)))
        assertEquals(SaveResult.Saved, store.save("x".repeat(400)))
    }

    @Test
    fun rejectsNonAsciiCharacter() {
        val store = storeWith(FakeCipher())
        assertEquals(SaveResult.NotAValidKey, store.save("test-key-not-real-\u00e9123456"))
        assertFalse(store.hasKey.value)
        assertTrue(prefs.all.isEmpty())
    }

    @Test
    fun rejectsEmbeddedNewlineAndControlCharacters() {
        val store = storeWith(FakeCipher())
        assertEquals(SaveResult.NotAValidKey, store.save("test-key-not-real\n-0123456"))
        assertEquals(SaveResult.NotAValidKey, store.save("test-key-not-real\u0000-0123456"))
        assertEquals(SaveResult.NotAValidKey, store.save("test-key-not-real\u007f-0123456"))
        assertFalse(store.hasKey.value)
        assertTrue(prefs.all.isEmpty())
    }

    @Test
    fun rejectedSaveKeepsTheExistingKey() {
        val store = storeWith(FakeCipher())
        store.save(validKey)
        assertEquals(SaveResult.NotAValidKey, store.save("test-key-not-real-\u00e9123456"))
        assertEquals(KeyRead.Found(validKey), store.read())
    }

    @Test
    fun readWithNoKeyIsNone() {
        val store = storeWith(FakeCipher())
        assertEquals(KeyRead.None, store.read())
        assertNull(store.lastFour())
        assertFalse(store.hasKey.value)
    }

    @Test
    fun encryptFailureIsAWriteFailureAndStoresNothing() {
        val cipher = object : SecretCipher {
            override fun encrypt(plain: ByteArray): ByteArray = throw GeneralSecurityException("secret detail")
            override fun decrypt(blob: ByteArray): ByteArray = blob
        }
        val store = storeWith(cipher)
        assertEquals(SaveResult.WriteFailed, store.save(validKey))
        assertTrue(prefs.all.isEmpty())
        assertFalse(store.hasKey.value)
    }

    // F6: only these three outcomes clear the key.

    private fun assertPermanentFailureClears(failure: Exception) {
        val saver = storeWith(FakeCipher())
        saver.save(validKey)
        val store = storeWith(ThrowingCipher(failure))
        assertTrue(store.hasKey.value)
        assertEquals(KeyRead.None, store.read())
        assertTrue(prefs.all.isEmpty())
        assertFalse(store.hasKey.value)
    }

    private fun assertTransientFailureKeeps(failure: Exception) {
        val saver = storeWith(FakeCipher())
        saver.save(validKey)
        val before = prefs.all.toMap()
        val store = storeWith(ThrowingCipher(failure))
        assertEquals(KeyRead.Locked, store.read())
        assertEquals(before, prefs.all.toMap())
        assertTrue(store.hasKey.value)
        // The ciphertext survives: the same key reads back once the cipher works again.
        assertEquals(KeyRead.Found(validKey), storeWith(FakeCipher()).read())
    }

    @Test
    fun badTagClearsAndReportsNoKey() = assertPermanentFailureClears(AEADBadTagException())

    @Test
    fun missingAliasClearsAndReportsNoKey() = assertPermanentFailureClears(KeyMissingException())

    @Test
    fun permanentlyInvalidatedClearsAndReportsNoKey() =
        assertPermanentFailureClears(android.security.keystore.KeyPermanentlyInvalidatedException())

    @Test
    fun otherSecurityFailureIsLockedAndKeepsCiphertext() =
        assertTransientFailureKeeps(InvalidKeyException("device locked"))

    @Test
    fun runtimeFailureIsLockedAndKeepsCiphertext() =
        assertTransientFailureKeeps(IllegalStateException("keystore busy"))

    @Test
    fun userNotAuthenticatedIsLockedAndKeepsCiphertext() =
        assertTransientFailureKeeps(android.security.keystore.UserNotAuthenticatedException())

    @Test
    fun corruptStoredValueClearsAndReportsNoKey() {
        prefs.edit().putString("api_key_v1", "!!not base64!!").commit()
        val store = storeWith(FakeCipher())
        assertTrue(store.hasKey.value)
        assertEquals(KeyRead.None, store.read())
        assertTrue(prefs.all.isEmpty())
        assertFalse(store.hasKey.value)
    }

    @Test
    fun removeClears() {
        val store = storeWith(FakeCipher())
        store.save(validKey)
        store.remove()
        assertEquals(KeyRead.None, store.read())
        assertFalse(store.hasKey.value)
        assertTrue(prefs.all.isEmpty())
    }

    @Test
    fun hasKeyReflectsExistingPrefsOnConstruction() {
        storeWith(FakeCipher()).save(validKey)
        assertTrue(storeWith(FakeCipher()).hasKey.value)
    }

    @Test
    fun usesSecretsPrefsName() {
        val store = ApiKeyStore.create(context, FakeCipher())
        assertEquals(SaveResult.Saved, store.save(validKey))
        val named = context.getSharedPreferences(AgentdroidStorage.SECRETS_PREFS, Context.MODE_PRIVATE)
        assertTrue(named.all.isNotEmpty())
        named.edit().clear().commit()
    }

    @Test
    fun resultsNeverPrintTheKey() {
        val store = storeWith(FakeCipher())
        store.save(validKey)
        val text = listOf(store.read().toString(), SaveResult.Saved.toString(), KeyRead.Found(validKey).toString())
        text.forEach { assertFalse(it, it.contains("test-key-not-real")) }
    }
}
