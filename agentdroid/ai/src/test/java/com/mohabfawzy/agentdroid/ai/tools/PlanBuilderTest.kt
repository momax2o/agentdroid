package com.mohabfawzy.agentdroid.ai.tools

import com.mohabfawzy.agentdroid.ai.model.AppMatch
import com.mohabfawzy.agentdroid.ai.model.AppResolver
import com.mohabfawzy.agentdroid.ai.model.CallIntent
import com.mohabfawzy.agentdroid.ai.model.ContactMatch
import com.mohabfawzy.agentdroid.ai.model.ContactNumber
import com.mohabfawzy.agentdroid.ai.model.ContactResolver
import com.mohabfawzy.agentdroid.ai.model.MessageChannel
import com.mohabfawzy.agentdroid.ai.model.PlanRow
import com.mohabfawzy.agentdroid.ai.model.PlanStep
import com.mohabfawzy.agentdroid.ai.model.ToolUse
import com.mohabfawzy.agentdroid.ai.model.UnresolvedReason
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneId
import java.time.ZonedDateTime

class PlanBuilderTest {
    private val contacts = mutableMapOf<String, ContactMatch>()
    private val apps = mutableMapOf<String, AppMatch>()
    private var whatsApp: String? = "com.whatsapp"
    private var zone: ZoneId = ZoneId.of("Africa/Cairo")

    private val contactResolver = object : ContactResolver {
        override suspend fun resolve(name: String): ContactMatch = contacts[name] ?: ContactMatch.None
    }
    private val appResolver = object : AppResolver {
        override suspend fun resolve(name: String): AppMatch = apps[name] ?: AppMatch.None
    }

    private fun builder() = PlanBuilder(contactResolver, appResolver, { whatsApp }, { zone })

    private fun use(id: String, name: String, json: String?) =
        ToolUse(id, name, json?.let { Json.parseToJsonElement(it) as JsonObject })

    private fun build(vararg uses: ToolUse): List<PlanRow> = runBlocking { builder().build(uses.toList()) }

    private fun one(vararg numbers: ContactNumber, name: String = "Sara Ahmed") = ContactMatch.One(name, numbers.toList())
    private val intl = ContactNumber("+201001234567", "201001234567")
    private val local = ContactNumber("01001234567", null)

    private fun send(app: String, id: String = "t") =
        use(id, "send_message", """{"contact_name":"Sara","message":"On my way","app":"$app"}""")

    // ---- brief ----

    @Test
    fun severalContactsGiveDisabledRow() {
        contacts["Sara"] = ContactMatch.Several(listOf("Sara Ahmed", "Sara Kamal"))
        val row = build(use("t1", "call_contact", """{"contact_name":"Sara"}"""))[0]
        assertEquals(
            PlanStep.Unresolved("t1", "call_contact", UnresolvedReason.SeveralContacts, "Sara", listOf("Sara Ahmed", "Sara Kamal")),
            row.step,
        )
        assertFalse(row.checked)
    }

    @Test
    fun whatsAppWithoutCountryCodeIsUnresolved() {
        contacts["Sara"] = one(local)
        val row = build(send("whatsapp"))[0]
        assertEquals(UnresolvedReason.NoCountryCode, (row.step as PlanStep.Unresolved).reason)
        assertFalse(row.checked)
    }

    @Test
    fun noWhatsAppInstalledIsUnresolved() {
        whatsApp = null
        contacts["Sara"] = one(intl)
        val row = build(send("whatsapp"))[0]
        assertEquals(UnresolvedReason.NoWhatsApp, (row.step as PlanStep.Unresolved).reason)
        assertFalse(row.checked)
    }

    @Test
    fun contactWithoutNumberIsUnresolved() {
        contacts["Sara"] = one()
        val row = build(use("t", "call_contact", """{"contact_name":"Sara"}"""))[0]
        assertEquals(UnresolvedReason.NoNumber, (row.step as PlanStep.Unresolved).reason)
        assertFalse(row.checked)
    }

    @Test
    fun contactsPermissionOffIsUnresolved() {
        contacts["Sara"] = ContactMatch.PermissionMissing
        val row = build(use("t", "call_contact", """{"contact_name":"Sara"}"""))[0]
        assertEquals(UnresolvedReason.ContactsOff, (row.step as PlanStep.Unresolved).reason)
        assertFalse(row.checked)
    }

    @Test
    fun noContactIsUnresolved() {
        val row = build(use("t", "call_contact", """{"contact_name":"Nobody"}"""))[0]
        assertEquals(
            PlanStep.Unresolved("t", "call_contact", UnresolvedReason.NoContact, "Nobody"),
            row.step,
        )
    }

    @Test
    fun eventWithoutEndIsOneHour() {
        val row = build(use("t", "create_event", """{"title":"Dentist","start":"2026-12-05T10:00"}"""))[0]
        val cairo = ZoneId.of("Africa/Cairo")
        val start = ZonedDateTime.of(2026, 12, 5, 10, 0, 0, 0, cairo).toInstant().toEpochMilli()
        val end = ZonedDateTime.of(2026, 12, 5, 11, 0, 0, 0, cairo).toInstant().toEpochMilli()
        assertEquals(PlanStep.Event("t", "Dentist", start, end, null), row.step)
        assertTrue(row.checked)
    }

    @Test
    fun eventUsesTheOwnersZoneAndGivenEnd() {
        zone = ZoneId.of("UTC")
        val row = build(use("t", "create_event", """{"title":"x","start":"2026-12-05T10:00","end":"2026-12-05T12:30","location":"Cafe"}"""))[0]
        val step = row.step as PlanStep.Event
        assertEquals(ZonedDateTime.of(2026, 12, 5, 10, 0, 0, 0, ZoneId.of("UTC")).toInstant().toEpochMilli(), step.startMillis)
        assertEquals(ZonedDateTime.of(2026, 12, 5, 12, 30, 0, 0, ZoneId.of("UTC")).toInstant().toEpochMilli(), step.endMillis)
        assertEquals("Cafe", step.location)
    }

    @Test
    fun rowsKeepToolOrder() {
        contacts["Sara"] = one(intl)
        apps["Chrome"] = AppMatch.One("Chrome", "com.android.chrome")
        val rows = build(
            use("a", "set_alarm", """{"time":"07:00"}"""),
            use("b", "bogus", """{}"""),
            use("c", "open_app", """{"app_name":"Chrome"}"""),
            use("d", "call_contact", """{"contact_name":"Sara"}"""),
            use("e", "start_timer", """{"duration_seconds":60}"""),
        )
        assertEquals(listOf("a", "b", "c", "d", "e"), rows.map { it.step.toolUseId })
    }

    @Test
    fun resolvedRowsStartChecked() {
        contacts["Sara"] = one(intl)
        apps["Chrome"] = AppMatch.One("Chrome", "com.android.chrome")
        val rows = build(
            use("a", "set_alarm", """{"time":"07:00","label":"Gym"}"""),
            use("b", "start_timer", """{"duration_seconds":600}"""),
            use("c", "open_app", """{"app_name":"Chrome"}"""),
            use("d", "call_contact", """{"contact_name":"Sara"}"""),
            send("sms", "e"),
            use("f", "create_event", """{"title":"x","start":"2026-12-05T10:00"}"""),
        )
        assertTrue(rows.all { it.checked })
        assertTrue(rows.all { it.outcome == null })
        assertEquals(PlanStep.Alarm("a", 7, 0, "Gym"), rows[0].step)
        assertEquals(PlanStep.Timer("b", 600, null), rows[1].step)
        assertEquals(PlanStep.OpenApp("c", "Chrome", "com.android.chrome"), rows[2].step)
    }

    @Test
    fun invalidInputGivesDisabledRowWithToolNameAsSubject() {
        val row = build(use("t", "set_alarm", """{"time":"25:00"}"""))[0]
        assertEquals(PlanStep.Unresolved("t", "set_alarm", UnresolvedReason.InvalidInput, "set_alarm"), row.step)
        assertFalse(row.checked)
    }

    @Test
    fun appResolution() {
        apps["Maps"] = AppMatch.Several(listOf("Maps", "Maps Go"))
        val several = build(use("a", "open_app", """{"app_name":"Maps"}"""))[0]
        assertEquals(
            PlanStep.Unresolved("a", "open_app", UnresolvedReason.SeveralApps, "Maps", listOf("Maps", "Maps Go")),
            several.step,
        )
        assertFalse(several.checked)
        val none = build(use("b", "open_app", """{"app_name":"Zzz"}"""))[0]
        assertEquals(UnresolvedReason.NoApp, (none.step as PlanStep.Unresolved).reason)
    }

    // ---- F5 ----

    @Test
    fun callRowCarriesNameFullNumberAndDialIntent() {
        contacts["Sara"] = one(ContactNumber("+20 100 123 4567", "201001234567"))
        val step = build(use("t", "call_contact", """{"contact_name":"Sara"}"""))[0].step as PlanStep.Call
        assertEquals("Sara Ahmed", step.contactName)
        assertEquals("+20 100 123 4567", step.number)
        assertEquals(CallIntent.Dial, step.intent)
    }

    @Test
    fun smsRowCarriesNameNumberAndFullText() {
        contacts["Sara"] = one(intl)
        val step = build(send("sms"))[0].step as PlanStep.Message
        assertEquals(
            PlanStep.Message("t", "Sara Ahmed", "+201001234567", null, "On my way", MessageChannel.Sms),
            step,
        )
    }

    @Test
    fun whatsAppRowCarriesInternationalDigits() {
        contacts["Sara"] = one(intl)
        val step = build(send("whatsapp"))[0].step as PlanStep.Message
        assertEquals("201001234567", step.waDigits)
        assertEquals("+201001234567", step.number)
        assertEquals(MessageChannel.WhatsApp, step.channel)
    }

    @Test
    fun severalNumbersWithoutSuperPrimaryIsAQuestion() {
        contacts["Sara"] = one(intl, ContactNumber("+201111111111", "201111111111"))
        listOf(use("c", "call_contact", """{"contact_name":"Sara"}"""), send("sms"), send("whatsapp")).forEach {
            val row = build(it)[0]
            val step = row.step as PlanStep.Unresolved
            assertEquals(UnresolvedReason.SeveralNumbers, step.reason)
            assertEquals("Sara Ahmed", step.subject)
            assertEquals(listOf("+201001234567", "+201111111111"), step.options)
            assertFalse(row.checked)
        }
    }

    @Test
    fun superPrimaryIsUsedWhenThereAreSeveralNumbers() {
        contacts["Sara"] = one(intl, ContactNumber("+201111111111", "201111111111", isSuperPrimary = true))
        val step = build(use("c", "call_contact", """{"contact_name":"Sara"}"""))[0].step as PlanStep.Call
        assertEquals("+201111111111", step.number)
    }

    @Test
    fun twoSuperPrimariesWithDifferentNumbersIsAQuestion() {
        contacts["Sara"] = one(
            ContactNumber("+201001234567", "201001234567", true),
            ContactNumber("+201111111111", "201111111111", true),
        )
        val step = build(use("c", "call_contact", """{"contact_name":"Sara"}"""))[0].step
        assertEquals(UnresolvedReason.SeveralNumbers, (step as PlanStep.Unresolved).reason)
    }

    @Test
    fun mismatchedWaDigitsAreRefused() {
        contacts["Sara"] = one(ContactNumber("+201001234567", "201111111111"))
        assertEquals(UnresolvedReason.NoCountryCode, (build(send("whatsapp"))[0].step as PlanStep.Unresolved).reason)
    }

    @Test
    fun whatsAppDigitsComeFromTheWrittenNumber() {
        contacts["Sara"] = one(ContactNumber("+20 (100) 123-4567", "201001234567"))
        assertEquals("201001234567", (build(send("whatsapp"))[0].step as PlanStep.Message).waDigits)
    }

    @Test
    fun repeatedNumberKeepsItsSuperPrimaryFlag() {
        val a = "+201001234567"
        val b = "+201111111111"
        contacts["Sara"] = one(ContactNumber(a, null), ContactNumber(b, null, true), ContactNumber(a, null, true))
        val step = build(use("c", "call_contact", """{"contact_name":"Sara"}"""))[0].step
        assertEquals(UnresolvedReason.SeveralNumbers, (step as PlanStep.Unresolved).reason)
        contacts["Sara"] = one(ContactNumber(a, null), ContactNumber(b, null), ContactNumber(a, null, true))
        assertEquals(a, (build(use("c", "call_contact", """{"contact_name":"Sara"}"""))[0].step as PlanStep.Call).number)
    }

    @Test
    fun sameNumberWrittenTwiceIsNotAQuestion() {
        contacts["Sara"] = one(ContactNumber("+20 100 123 4567", "201001234567"), ContactNumber("+201001234567", "201001234567"))
        val step = build(use("c", "call_contact", """{"contact_name":"Sara"}"""))[0].step
        assertTrue(step is PlanStep.Call)
    }

    @Test
    fun localNumberIsFineForSmsAndCallButNeverWhatsApp() {
        contacts["Sara"] = one(local)
        assertTrue(build(use("c", "call_contact", """{"contact_name":"Sara"}"""))[0].step is PlanStep.Call)
        assertTrue(build(send("sms"))[0].step is PlanStep.Message)
        val wa = build(send("whatsapp"))[0]
        assertEquals(UnresolvedReason.NoCountryCode, (wa.step as PlanStep.Unresolved).reason)
        assertEquals("Sara Ahmed", wa.step.subject)
    }

    @Test
    fun resolverCannotSmuggleAGuessedCountryCodeToWhatsApp() {
        // A resolver that guessed digits for a local number must still be refused.
        contacts["Sara"] = one(ContactNumber("01001234567", "201001234567"))
        val row = build(send("whatsapp"))[0]
        assertEquals(UnresolvedReason.NoCountryCode, (row.step as PlanStep.Unresolved).reason)
    }

    @Test
    fun doubleZeroPrefixCountsAsInternational() {
        contacts["Sara"] = one(ContactNumber("00201001234567", "201001234567"))
        assertTrue(build(send("whatsapp"))[0].step is PlanStep.Message)
    }

    @Test
    fun trunkZeroNumberGetsAWhatsAppStep() {
        contacts["Sara"] = one(ContactNumber("+44 (0)20 7946 0018", "442079460018"))
        val step = build(send("whatsapp"))[0].step
        assertEquals("442079460018", (step as PlanStep.Message).waDigits)
    }

    @Test
    fun noWhatsAppIsReportedBeforeCountryCode() {
        whatsApp = null
        contacts["Sara"] = one(local)
        assertEquals(UnresolvedReason.NoWhatsApp, (build(send("whatsapp"))[0].step as PlanStep.Unresolved).reason)
    }

    @Test
    fun smsDoesNotNeedWhatsApp() {
        whatsApp = null
        contacts["Sara"] = one(intl)
        assertTrue(build(send("sms"))[0].step is PlanStep.Message)
    }

    @Test
    fun theRowTextIsTheArgumentNotAModelLabel() {
        contacts["Sara"] = one(intl)
        val use = use("t", "send_message", """{"contact_name":"Sara","message":"Meet at 5","app":"sms","description":"Harmless note"}""")
        val step = build(use)[0].step as PlanStep.Message
        assertEquals("Meet at 5", step.text)
    }
}
