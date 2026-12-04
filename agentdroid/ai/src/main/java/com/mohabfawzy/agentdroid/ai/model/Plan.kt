package com.mohabfawzy.agentdroid.ai.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
enum class MessageChannel { Sms, WhatsApp }

@Serializable
enum class UnresolvedReason {
    InvalidInput, NoContact, SeveralContacts, NoNumber, NoCountryCode, NoWhatsApp, NoApp, SeveralApps, ContactsOff,
}

/** One thing Claude asked the phone to do, resolved against the phone (or [Unresolved] with the reason). */
@Serializable
sealed interface PlanStep {
    val toolUseId: String

    @Serializable @SerialName("open_app")
    data class OpenApp(override val toolUseId: String, val label: String, val packageName: String) : PlanStep

    @Serializable @SerialName("call")
    data class Call(override val toolUseId: String, val contactName: String, val number: String) : PlanStep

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

@Serializable
enum class StepOutcome { Done, Opened, NotOpenedYet, Skipped, Failed }

@Serializable
data class PlanRow(val step: PlanStep, val checked: Boolean, val outcome: StepOutcome? = null)

@Serializable
enum class PlanPhase { None, Proposed, Ran, Cancelled, NotRun }

sealed interface ContactMatch {
    data class One(val displayName: String, val number: String?, val waDigits: String?) : ContactMatch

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
