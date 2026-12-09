package com.mohabfawzy.agentdroid.ui.ai.actions

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import com.mohabfawzy.agentdroid.ai.model.PlanExecutor
import com.mohabfawzy.agentdroid.ai.model.PlanStep
import com.mohabfawzy.agentdroid.ai.model.StepOutcome
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Runs plan steps by starting Android intents on the main thread. [StepOutcome.Done] for an alarm or timer
 * only means the intent was handed to the Clock app. Calls and messages open prefilled; the owner sends.
 */
class AndroidPlanExecutor(
    private val context: Context,
    private val mainDispatcher: CoroutineDispatcher = Dispatchers.Main,
) : PlanExecutor {
    override suspend fun runSilent(step: PlanStep): StepOutcome =
        if (step is PlanStep.Alarm || step is PlanStep.Timer) start(step, StepOutcome.Done) else StepOutcome.Failed

    override suspend fun open(step: PlanStep): StepOutcome =
        if (step is PlanStep.Alarm || step is PlanStep.Timer) StepOutcome.Failed else start(step, StepOutcome.Opened)

    override fun whatsAppPackage(): String? = WHATSAPP_PACKAGES.firstOrNull { installed(it) }

    private suspend fun start(step: PlanStep, success: StepOutcome): StepOutcome = withContext(mainDispatcher) {
        try {
            val intent = intentFor(step) ?: return@withContext StepOutcome.Failed
            context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            success
        } catch (_: ActivityNotFoundException) {
            StepOutcome.Failed
        } catch (_: SecurityException) {
            StepOutcome.Failed
        } catch (_: IllegalArgumentException) {
            StepOutcome.Failed
        }
    }

    private fun intentFor(step: PlanStep): Intent? = when (step) {
        is PlanStep.Alarm -> StepIntents.alarm(step)
        is PlanStep.Timer -> StepIntents.timer(step)
        is PlanStep.Event -> StepIntents.event(step)
        is PlanStep.Call -> StepIntents.call(step)
        is PlanStep.Message -> StepIntents.message(step, whatsAppPackage())
        is PlanStep.OpenApp -> StepIntents.openApp(context, step)
        is PlanStep.Unresolved -> null
    }

    @Suppress("DEPRECATION")
    private fun installed(pkg: String): Boolean = try {
        context.packageManager.getApplicationInfo(pkg, 0)
        true
    } catch (_: PackageManager.NameNotFoundException) {
        false
    }

    private companion object {
        val WHATSAPP_PACKAGES = listOf("com.whatsapp", "com.whatsapp.w4b")
    }
}
