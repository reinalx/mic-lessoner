package com.proactivedevs.lessoner.domain.metrics

import java.math.BigDecimal

data class EvolutionTrend(
    val recent: TrendBlockAverage,
    val previous: TrendBlockAverage,
    val difference: BigDecimal?,
    val trend: Trend?,
) {
    companion object {
        fun between(
            recent: TrendBlockAverage,
            previous: TrendBlockAverage,
        ): EvolutionTrend {
            val current = recent.errorsPerClass
            val earlier = previous.errorsPerClass
            return if (current == null || earlier == null) {
                EvolutionTrend(recent, previous, null, null)
            } else {
                EvolutionTrend(recent, previous, current - earlier, Trend.betweenAverages(current, earlier))
            }
        }
    }
}
