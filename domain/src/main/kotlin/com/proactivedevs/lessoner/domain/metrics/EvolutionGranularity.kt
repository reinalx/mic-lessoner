package com.proactivedevs.lessoner.domain.metrics

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.TemporalAdjusters

enum class EvolutionGranularity(
    val blockSize: Int,
) {
    WEEK(blockSize = 4),
    MONTH(blockSize = 3),
    ;

    fun periodContaining(day: LocalDate): DateRange =
        when (this) {
            WEEK ->
                DateRange(
                    day.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)),
                    day.with(TemporalAdjusters.nextOrSame(DayOfWeek.SUNDAY)),
                )
            MONTH -> DateRange(day.withDayOfMonth(1), day.with(TemporalAdjusters.lastDayOfMonth()))
        }

    fun previous(period: DateRange): DateRange = this.periodContaining(period.from.minusDays(1))
}
