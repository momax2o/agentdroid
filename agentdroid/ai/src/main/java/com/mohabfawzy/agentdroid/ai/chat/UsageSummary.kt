package com.mohabfawzy.agentdroid.ai.chat

import com.mohabfawzy.agentdroid.ai.api.ModelCatalog
import com.mohabfawzy.agentdroid.ai.model.UsageRow

/**
 * One month's totals. [tokens] counts every token billed (input, output, cache writes and
 * reads); [costUsd] is the priced part only; [unpriced] is true when some model was not in
 * [ModelCatalog] (for example a fallback model), so the cost is a floor.
 */
data class UsageSummary(val tokens: Long, val costUsd: Double, val unpriced: Boolean)

/** Sums the ledger rows of [month] ("yyyy-MM"). Each row is priced by its own model. */
fun summarizeUsage(rows: List<UsageRow>, month: String): UsageSummary {
    var tokens = 0L
    var cost = 0.0
    var unpriced = false
    for (row in rows) {
        if (row.month != month) continue
        val u = row.usage
        tokens += u.input + u.output + u.cacheWrite + u.cacheRead
        val priced = ModelCatalog.costUsd(row.model, u)
        if (priced == null) unpriced = true else cost += priced
    }
    return UsageSummary(tokens, cost, unpriced)
}
