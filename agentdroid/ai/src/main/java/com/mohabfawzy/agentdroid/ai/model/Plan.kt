package com.mohabfawzy.agentdroid.ai.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
enum class MessageChannel { Sms, WhatsApp }

/** How a call row is run. Only [Dial] exists: the dialer opens prefilled and the owner presses call. */
@Serializable
enum class CallIntent { Dial }

@Serializable
enum class UnresolvedReason {
    InvalidInput, NoContact, SeveralContacts, SeveralNumbers, NoNumber, NoCountryCode, NoWhatsApp, NoApp, SeveralApps, ContactsOff,
}

/** One thing Claude asked the phone to do, resolved against the phone (or [Unresolved] with the reason). */
@Serializable
sealed interface PlanStep {
    val toolUseId: String

    @Serializable @SerialName("open_app")
    data class OpenApp(override val toolUseId: String, val label: String, val packageName: String) : PlanStep

    /** [number] is the full number the dialer opens with. [intent] is always [CallIntent.Dial]: a call is never placed directly. */
    @Serializable @SerialName("call")
    data class Call(
        override val toolUseId: String,
        val contactName: String,
        val number: String,
        val intent: CallIntent = CallIntent.Dial,
    ) : PlanStep

    @Serializable @SerialName("message")
    data class Message(
        override val toolUseId: String,
        val contactName: String,
        val number: String,
        val waDigits: String?,
        val text: String,
        val channel: MessageChannel,
    ) : PlanStep

    @Serializable @SerialName("alarm")
    data class Alarm(override val toolUseId: String, val hour: Int, val minute: Int, val label: String?) : PlanStep

    @Serializable @SerialName("timer")
    data class Timer(override val toolUseId: String, val seconds: Int, val label: String?) : PlanStep

    @Serializable @SerialName("event")
    data class Event(
        override val toolUseId: String,
        val title: String,
        val startMillis: Long,
        val endMillis: Long,
        val location: String?,
    ) : PlanStep

    @Serializable @SerialName("unresolved")
    data class Unresolved(
        override val toolUseId: String,
        val toolName: String,
        val reason: UnresolvedReason,
        val subject: String,
        val options: List<String> = emptyList(),
    ) : PlanStep
}

/** Alarm and Timer run without opening an app. */
val PlanStep.isSilent: Boolean get() = this is PlanStep.Alarm || this is PlanStep.Timer

/** [Done] means only that the intent was started; the Clock app may still refuse it. Word it "Sent to Clock". */
@Serializable
enum class StepOutcome { Done, Opened, NotOpenedYet, Skipped, Failed }

@Serializable
data class PlanRow(val step: PlanStep, val checked: Boolean, val outcome: StepOutcome? = null)

@Serializable
enum class PlanPhase { None, Proposed, Ran, Cancelled, NotRun }

/**
 * One phone number of a contact. [waDigits] is the number's digits with its country code (no "+"),
 * and is null whenever the country is not known from the number itself. A resolver must never guess
 * a country from the SIM. [isSuperPrimary] is the contact's chosen default number.
 */
data class ContactNumber(val number: String, val waDigits: String?, val isSuperPrimary: Boolean = false)

sealed interface ContactMatch {
    /** Every number the contact has, so the plan can ask when there is no clear default. */
    data class One(val displayName: String, val numbers: List<ContactNumber>) : ContactMatch

    /** At most 3 names. */
    data class Several(val names: List<String>) : ContactMatch
    data object None : ContactMatch
    data object PermissionMissing : ContactMatch
}

interface ContactResolver {
    suspend fun resolve(name: String): ContactMatch
}

sealed interface AppMatch {
    data class One(val label: String, val packageName: String) : AppMatch
    data class Several(val labels: List<String>) : AppMatch
    data object None : AppMatch
}

interface AppResolver {
    suspend fun resolve(name: String): AppMatch
}

interface PlanExecutor {
    /** Alarm, Timer: [StepOutcome.Done] or [StepOutcome.Failed]. */
    suspend fun runSilent(step: PlanStep): StepOutcome

    /** OpenApp, Call, Message, Event: [StepOutcome.Opened] or [StepOutcome.Failed]. */
    suspend fun open(step: PlanStep): StepOutcome

    /** "com.whatsapp", else "com.whatsapp.w4b", else null. */
    fun whatsAppPackage(): String?
}
