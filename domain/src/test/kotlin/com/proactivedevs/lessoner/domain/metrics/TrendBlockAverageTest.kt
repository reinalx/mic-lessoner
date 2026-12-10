package com.proactivedevs.lessoner.domain.metrics

import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import java.math.BigDecimal
import java.time.LocalDate

class TrendBlockAverageTest {
    private val period = DateRange(LocalDate.of(2026, 11, 16), LocalDate.of(2026, 12, 13))

    @Test
    fun givenPeriodsWithClasses_whenOf_thenAveragesTheSumsAndNotTheAverages() {
        // Given
        val counts = listOf(PeriodCounts(10, 0, 1, 10), PeriodCounts(3, 0, 3, 3))

        // When
        val block = TrendBlockAverage.of(this.period, counts)

        // Then
        assertThat(block).isEqualTo(TrendBlockAverage(this.period, 4, BigDecimal("3.3")))
    }

    @Test
    fun givenNoClasses_whenOf_thenHasNoAverage() {
        // Given
        val counts = listOf(PeriodCounts(3, 1, 0, 0), PeriodCounts(0, 0, 0, 0))

        // When
        val block = TrendBlockAverage.of(this.period, counts)

        // Then
        assertThat(block).isEqualTo(TrendBlockAverage(this.period, 0, null))
    }
}
