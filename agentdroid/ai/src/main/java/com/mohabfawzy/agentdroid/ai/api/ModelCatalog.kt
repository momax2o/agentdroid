package com.mohabfawzy.agentdroid.ai.api

import androidx.annotation.StringRes
import com.mohabfawzy.agentdroid.ai.R
import com.mohabfawzy.agentdroid.ai.model.Usage

/** The models the owner can pick, with the prices the usage line is built from (R22). */
object ModelCatalog {
    /** Prices per million tokens that replace the base ones when the prompt is over 100K tokens. */
    data class PriceTier(val inputPerM: Double, val outputPerM: Double, val cacheReadPerM: Double)

    data class ModelInfo(
        val id: String,
        @StringRes val label: Int,
        val inputPerM: Double,
        val outputPerM: Double,
        val cacheReadPerM: Double,
        /**
         * False for Haiku 5.5. With `fallbacks: "default"` Haiku stays declined (it has no
         * fallback model); only the array form is a 400. Either way we send no fallbacks for it.
         */
        val supportsFallbacks: Boolean,
        val above100kPrompt: PriceTier? = null,
    )

    const val DEFAULT = "claude-opus-5-5"

    /** Cache writes cost 1.25x the input price. */
    private const val CACHE_WRITE_FACTOR = 1.25
    private const val LONG_PROMPT_TOKENS = 100_000L

    val all: List<ModelInfo> = listOf(
        ModelInfo("claude-fable-5-2", R.string.ai_model_fable, 8.0, 40.0, 0.20, supportsFallbacks = true),
        ModelInfo("claude-opus-5-5", R.string.ai_model_opus, 4.0, 20.0, 0.20, supportsFallbacks = true),
        ModelInfo("claude-sonnet-5-5", R.string.ai_model_sonnet, 2.0, 10.0, 0.10, supportsFallbacks = true),
        // Haiku's cache-read price is not published: estimated at 0.1x input.
        ModelInfo(
            "claude-haiku-5-5", R.string.ai_model_haiku, 0.10, 0.50, 0.01, supportsFallbacks = false,
            above100kPrompt = PriceTier(0.50, 2.50, 0.05),
        ),
    )

    fun find(id: String): ModelInfo? = all.firstOrNull { it.id == id }

    /** Dollars for [usage] on [model]; null when the model is not in the catalog (for example a fallback model). */
    fun costUsd(model: String, usage: Usage): Double? {
        val info = find(model) ?: return null
        val promptTokens = usage.input + usage.cacheWrite + usage.cacheRead
        val tier = info.above100kPrompt?.takeIf { promptTokens > LONG_PROMPT_TOKENS }
        val input = tier?.inputPerM ?: info.inputPerM
        val output = tier?.outputPerM ?: info.outputPerM
        val cacheRead = tier?.cacheReadPerM ?: info.cacheReadPerM
        return (usage.input * input +
            usage.output * output +
            usage.cacheWrite * input * CACHE_WRITE_FACTOR +
            usage.cacheRead * cacheRead) / 1_000_000.0
    }
}
