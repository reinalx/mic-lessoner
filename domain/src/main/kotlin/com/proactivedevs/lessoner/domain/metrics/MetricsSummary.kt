package com.proactivedevs.lessoner.domain.metrics

data class MetricsSummary(
    val period: DateRange,
    val comparisonPeriod: DateRange,
    val current: PeriodMetrics,
    val previous: PeriodMetrics?,
    val changes: MetricsChanges?,
) {
    val sameLength: Boolean
        get() = this.period.days == this.comparisonPeriod.days

    companion object {
        fun of(
            period: DateRange,
            comparisonPeriod: DateRange,
            currentCounts: PeriodCounts,
            previousCounts: PeriodCounts,
        ): MetricsSummary {
            val current = PeriodMetrics.of(currentCounts)
            val previous = PeriodMetrics.of(previousCounts).takeIf { it.hasData }
            val changes =
                previous?.let { MetricsChanges.between(current, it, period.days == comparisonPeriod.days) }
            return MetricsSummary(period, comparisonPeriod, current, previous, changes)
        }
    }
}
