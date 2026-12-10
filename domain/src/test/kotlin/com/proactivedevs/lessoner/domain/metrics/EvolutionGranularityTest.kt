package com.proactivedevs.lessoner.domain.metrics

import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource
import java.time.LocalDate

class EvolutionGranularityTest {
    @ParameterizedTest
    @CsvSource(
        "WEEK, 2026-12-10, 2026-12-07, 2026-12-13",
        "WEEK, 2026-12-07, 2026-12-07, 2026-12-13",
        "WEEK, 2026-12-13, 2026-12-07, 2026-12-13",
        "MONTH, 2026-12-10, 2026-12-01, 2026-12-31",
    )
    fun givenADay_whenPeriodContaining_thenIsItsWholeWeekOrMonth(
        granularity: EvolutionGranularity,
        day: LocalDate,
        from: LocalDate,
        to: LocalDate,
    ) {
        // When
        val period = granularity.periodContaining(day)

        // Then
        assertThat(period).isEqualTo(DateRange(from, to))
    }

    @ParameterizedTest
    @CsvSource(
        "WEEK, 2027-01-04, 2026-12-28, 2027-01-03",
        "MONTH, 2026-03-01, 2026-02-01, 2026-02-28",
        "MONTH, 2028-03-01, 2028-02-01, 2028-02-29",
    )
    fun givenAPeriod_whenPrevious_thenIsTheOneRightBefore(
        granularity: EvolutionGranularity,
        day: LocalDate,
        from: LocalDate,
        to: LocalDate,
    ) {
        // Given
        val period = granularity.periodContaining(day)

        // When
        val previous = granularity.previous(period)

        // Then
        assertThat(previous).isEqualTo(DateRange(from, to))
    }
}
