package com.example.data.util

import com.example.data.model.PredictionSlip

object SlipFormatter {

    fun formatSingleSlip(slip: PredictionSlip): String = buildString {
        appendLine("PIUS TZ AI — ${slip.horizon.title}")
        appendLine("Timezone: ${EatTime.DISPLAY_NAME} | Updated: ${EatTime.formatDateTimeEat(slip.createdAtMillis)}")
        appendLine("Target Odds: ${slip.targetOdds} | Est. Total Odds: ${slip.estimatedTotalOdds}")
        appendLine("Odds Status: ${slip.oddsStatusTag}")
        appendLine()
        appendLine("Match | League | Market | Est. Odds | Est. Prob. | API Source | 1-Line Rationale")
        slip.legs.forEach { leg ->
            appendLine(leg.toPipeRow())
        }
        if (slip.apiNotes.isNotBlank()) {
            appendLine()
            appendLine("API Notes: ${slip.apiNotes}")
        }
        appendLine()
        append("Model-estimated probability only (never 100% certainty). Verify live odds on your bookmaker.")
    }

    fun formatAllSlips(slips: List<PredictionSlip>): String =
        slips.joinToString("\n\n----------------------------------------\n\n") {
            formatSingleSlip(it)
        }
}
