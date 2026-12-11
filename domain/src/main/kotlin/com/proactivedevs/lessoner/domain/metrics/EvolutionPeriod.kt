package com.proactivedevs.lessoner.domain.metrics

data class EvolutionPeriod(
    val period: DateRange,
    val metrics: PeriodMetrics,
    val inProgress: Boolean,
    val inSelection: Boolean,
    val block: TrendBlock?,
    val comparison: PeriodComparison? = null,
) {
    fun comparedWith(earlier: List<EvolutionPeriod>): EvolutionPeriod {
        val average = this.metrics.errorsPerClass ?: return this
        val reference = earlier.lastOrNull { it.metrics.errorsPerClass != null } ?: return this
        val referenceAverage = requireNotNull(reference.metrics.errorsPerClass)
        return this.copy(
            comparison =
                PeriodComparison(
                    period = reference.period,
                    errorsPerClass = referenceAverage,
                    difference = average - referenceAverage,
                    trend = Trend.betweenAverages(average, referenceAverage),
                ),
        )
    }
}
