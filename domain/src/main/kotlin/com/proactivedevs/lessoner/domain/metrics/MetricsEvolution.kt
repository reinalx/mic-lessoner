package com.proactivedevs.lessoner.domain.metrics

import java.time.LocalDate

data class MetricsEvolution(
    val granularity: EvolutionGranularity,
    val periods: List<EvolutionPeriod>,
    val trend: EvolutionTrend,
) {
    companion object {
        fun of(
            granularity: EvolutionGranularity,
            counted: List<Pair<DateRange, PeriodCounts>>,
            selection: DateRange,
            today: LocalDate,
            firstActivity: LocalDate?,
        ): MetricsEvolution {
            val recent = counted.takeLast(granularity.blockSize)
            val previous = counted.dropLast(granularity.blockSize).takeLast(granularity.blockSize)
            val periods =
                counted.map { (period, counts) ->
                    EvolutionPeriod(
                        period = period,
                        metrics = PeriodMetrics.of(counts),
                        inProgress = today in period,
                        inSelection = period.overlaps(selection),
                        block =
                            when {
                                recent.any { it.first == period } -> TrendBlock.RECENT
                                previous.any { it.first == period } -> TrendBlock.PREVIOUS
                                else -> null
                            },
                    )
                }
            val sinceFirstActivity = periods.filter { firstActivity != null && firstActivity <= it.period.to }
            return MetricsEvolution(
                granularity = granularity,
                periods =
                    sinceFirstActivity.mapIndexed { index, period ->
                        period.comparedWith(sinceFirstActivity.take(index))
                    },
                trend = EvolutionTrend.between(blockAverage(recent), blockAverage(previous)),
            )
        }

        private fun blockAverage(block: List<Pair<DateRange, PeriodCounts>>): TrendBlockAverage =
            TrendBlockAverage.of(
                period = DateRange(block.first().first.from, block.last().first.to),
                counts = block.map { it.second },
            )
    }
}
