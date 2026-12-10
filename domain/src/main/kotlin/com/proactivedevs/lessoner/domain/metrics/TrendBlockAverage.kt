package com.proactivedevs.lessoner.domain.metrics

import java.math.BigDecimal

data class TrendBlockAverage(
    val period: DateRange,
    val classes: Int,
    val errorsPerClass: BigDecimal?,
) {
    companion object {
        fun of(
            period: DateRange,
            counts: List<PeriodCounts>,
        ): TrendBlockAverage {
            val metrics = PeriodMetrics.of(counts.reduce(PeriodCounts::plus))
            return TrendBlockAverage(period, metrics.classes, metrics.errorsPerClass)
        }
    }
}
