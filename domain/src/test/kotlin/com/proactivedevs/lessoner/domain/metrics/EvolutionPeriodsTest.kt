package com.proactivedevs.lessoner.domain.metrics

import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource
import java.time.LocalDate

class EvolutionPeriodsTest {
    @ParameterizedTest
    @CsvSource(
        "WEEK, 2026-12-10, 2026-09-21, 2026-09-27, 2026-12-07, 2026-12-13",
        "MONTH, 2026-12-10, 2026-01-01, 2026-01-31, 2026-12-01, 2026-12-31",
        "MONTH, 2027-02-15, 2026-03-01, 2026-03-31, 2027-02-01, 2027-02-28",
    )
    fun givenADay_whenEndingAt_thenReturnsTwelvePeriodsOldestFirst(
        granularity: EvolutionGranularity,
        day: LocalDate,
        firstFrom: LocalDate,
        firstTo: LocalDate,
        lastFrom: LocalDate,
        lastTo: LocalDate,
    ) {
        // When
        val periods = EvolutionPeriods.endingAt(day, granularity)

        // Then
        assertThat(periods).hasSize(12)
        assertThat(periods.first()).isEqualTo(DateRange(firstFrom, firstTo))
        assertThat(periods.last()).isEqualTo(DateRange(lastFrom, lastTo))
    }
}
