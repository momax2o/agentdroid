package com.mohabfawzy.agentdroid.ai.model

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import kotlinx.serialization.descriptors.elementDescriptors
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class AiErrorTest {
    private val context: Context get() = ApplicationProvider.getApplicationContext()
    private val json = Json

    /** One sample of each error; kept honest by [theSampleListCoversEverySealedSubclass]. */
    private val all: List<AiError> = listOf(
        AiError.NoKey,
        AiError.KeyLocked,
        AiError.InvalidKey,
        AiError.Billing,
        AiError.Permission("detail"),
        AiError.BadRequest("detail"),
        AiError.RateLimited(12),
        AiError.ProviderDown,
        AiError.Offline,
        AiError.Refused,
        AiError.CutShort,
        AiError.SpeechNotUnderstood,
        AiError.MicPermission,
        AiError.SpeechPackMissing,
        AiError.SpeechUnavailable,
    )

    private fun text(m: UiMessage) = context.getString(m.res, *m.args.toTypedArray())

    @Test
    fun theSampleListCoversEverySealedSubclass() {
        // The sealed serializer knows every subclass; a new AiError that is missing from `all` fails here.
        val declared = AiError.serializer().descriptor.getElementDescriptor(1).elementDescriptors
            .map { it.serialName }.toSet()
        val sampled = all.map {
            json.encodeToJsonElement(AiError.serializer(), it).jsonObject["type"]!!.jsonPrimitive.content
        }.toSet()
        assertEquals(15, declared.size)
        assertEquals(declared, sampled)
    }

    @Test
    fun everyErrorHasAMessageAndAnAction() {
        for (error in all) {
            val message = text(error.messageRes())
            assertTrue("$error has no message", message.isNotBlank())
            assertFalse("$error message is not one line", message.contains('\n'))
            assertTrue("$error has no action", error.actions().isNotEmpty())
        }
    }

    @Test
    fun actionsFollowTheTable() {
        assertEquals(listOf(AiAction.OpenSettings), AiError.NoKey.actions())
        assertEquals(listOf(AiAction.OpenSettings, AiAction.Retry), AiError.Billing.actions())
        assertEquals(listOf(AiAction.NewChat), AiError.BadRequest(null).actions())
        assertEquals(listOf(AiAction.TypeInstead), AiError.Refused.actions())
        assertEquals(listOf(AiAction.TryAgain, AiAction.TypeInstead), AiError.SpeechNotUnderstood.actions())
        assertEquals(listOf(AiAction.Allow, AiAction.TypeInstead), AiError.MicPermission.actions())
        assertEquals(listOf(AiAction.Download, AiAction.TypeInstead), AiError.SpeechPackMissing.actions())
    }

    @Test
    fun rateLimitedWithSecondsShowsTheCountdown() {
        val message = AiError.RateLimited(12).messageRes()
        assertEquals(listOf<Any>(12), message.args)
        assertEquals("Too many requests right now. Try again in 12 s.", text(message))
    }

    @Test
    fun rateLimitedWithoutSecondsUsesPlainMessage() {
        val message = AiError.RateLimited(null).messageRes()
        assertTrue(message.args.isEmpty())
        assertEquals("Too many requests right now.", text(message))
    }
}
