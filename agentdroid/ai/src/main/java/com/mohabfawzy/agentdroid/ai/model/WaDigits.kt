package com.mohabfawzy.agentdroid.ai.model

private val TRUNK_ZERO = Regex("""^\s*(\d{1,3})\s*\(0\)""")
private const val ALLOWED_SEPARATORS = " \t-().\u00A0"

/**
 * The WhatsApp digits of a written phone number: its digits with the country code and no "+".
 * Only a number that carries its own country code ("+" or "00" prefix) has any; a local number gives
 * null because a country is never guessed. A trunk "(0)" written right after the country code is dropped.
 * Both the plan builder and the phone's contact resolver use this, so they always agree.
 */
fun waDigitsOf(number: String): String? {
    val text = number.trim()
    val rest = when {
        text.startsWith("+") -> text.removePrefix("+")
        text.startsWith("00") -> text.removePrefix("00")
        else -> return null
    }
    val withoutTrunk = TRUNK_ZERO.replaceFirst(rest, "$1")
    if (withoutTrunk.any { !it.isDigit() && it !in ALLOWED_SEPARATORS }) return null
    return withoutTrunk.filter { it.isDigit() }.takeIf { it.isNotEmpty() }
}
