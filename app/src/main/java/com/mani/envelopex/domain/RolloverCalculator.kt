package com.mani.envelopex.domain

import com.mani.envelopex.domain.model.EnvelopeBalance
import com.mani.envelopex.domain.model.RolloverRule

data class RolloverPlan(
    val rule: RolloverRule,
    val carryByEnvelope: Map<String, Long>,
    val toSavingsPaise: Long,
) {
    val hasCarry: Boolean get() = carryByEnvelope.values.any { it != 0L } || toSavingsPaise != 0L
}

/**
 * Pure rollover rules, applied when a new salary month starts.
 *
 * CARRY: every balance (positive or negative) follows its envelope.
 * MOVE_TO_SAVINGS: positive leftovers from other envelopes move to Savings; negative
 * balances stay put so debt is never silently erased. The Savings envelope's own
 * balance also carries. If there is no Savings envelope, everything carries.
 * RESET: all envelopes start from zero.
 */
object RolloverCalculator {

    fun plan(
        previous: List<EnvelopeBalance>,
        rule: RolloverRule,
        savingsEnvelopeId: String?,
    ): RolloverPlan = when (rule) {
        RolloverRule.RESET -> RolloverPlan(rule, emptyMap(), 0L)

        RolloverRule.CARRY -> RolloverPlan(
            rule = rule,
            carryByEnvelope = previous.associate { it.envelope.id to it.balancePaise }
                .filterValues { it != 0L },
            toSavingsPaise = 0L,
        )

        RolloverRule.MOVE_TO_SAVINGS -> {
            if (savingsEnvelopeId == null) {
                RolloverPlan(
                    rule = rule,
                    carryByEnvelope = previous.associate { it.envelope.id to it.balancePaise }
                        .filterValues { it != 0L },
                    toSavingsPaise = 0L,
                )
            } else {
                val carry = linkedMapOf<String, Long>()
                var toSavings = 0L
                previous.forEach { balance ->
                    val amount = balance.balancePaise
                    when {
                        amount < 0L -> carry[balance.envelope.id] = amount
                        balance.envelope.id == savingsEnvelopeId -> carry[balance.envelope.id] = amount
                        amount > 0L -> toSavings += amount
                    }
                }
                RolloverPlan(rule, carry, toSavings)
            }
        }
    }

    /**
     * Returns the new allocation map. [baseAllocations] is this month's split before
     * rollover; carry and savings transfers are added on top.
     */
    fun apply(
        baseAllocations: Map<String, Long>,
        plan: RolloverPlan,
        savingsEnvelopeId: String?,
    ): Map<String, Long> {
        val result = baseAllocations.toMutableMap()
        plan.carryByEnvelope.forEach { (envelopeId, amount) ->
            result[envelopeId] = (result[envelopeId] ?: 0L) + amount
        }
        if (plan.toSavingsPaise != 0L && savingsEnvelopeId != null) {
            result[savingsEnvelopeId] = (result[savingsEnvelopeId] ?: 0L) + plan.toSavingsPaise
        }
        return result
    }

    fun previewTotal(plan: RolloverPlan): Long =
        plan.carryByEnvelope.values.sum() + plan.toSavingsPaise
}
