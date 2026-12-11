package com.proactivedevs.lessoner.domain.metrics

import java.time.LocalDate

object EvolutionPeriods {
    private const val COUNT = 12

    fun endingAt(
        day: LocalDate,
        granularity: EvolutionGranularity,
    ): List<DateRange> =
        generateSequence(granularity.periodContaining(day), granularity::previous)
            .take(COUNT)
            .toList()
            .asReversed()
}
