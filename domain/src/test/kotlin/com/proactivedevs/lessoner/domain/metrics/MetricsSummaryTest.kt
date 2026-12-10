package com.proactivedevs.lessoner.domain.metrics

import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import java.time.LocalDate

class MetricsSummaryTest {
    private val period = DateRange(LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 10))
    private val sameDays = DateRange(LocalDate.of(2026, 11, 1), LocalDate.of(2026, 11, 10))
    private val wholeMonth = DateRange(LocalDate.of(2026, 11, 1), LocalDate.of(2026, 11, 30))
    private val current = PeriodCounts(7, 2, 2, 5)
    private val previous = PeriodCounts(9, 1, 3, 8)
    private val empty = PeriodCounts(0, 0, 0, 0)

    @Test
    fun givenComparisonData_whenOf_thenComparesBothPeriods() {
        // When
        val summary = MetricsSummary.of(period, sameDays, current, previous)

        // Then
        assertThat(summary.period).isEqualTo(period)
        assertThat(summary.comparisonPeriod).isEqualTo(sameDays)
        assertThat(summary.sameLength).isTrue()
        assertThat(summary.current).isEqualTo(PeriodMetrics.of(current))
        assertThat(summary.previous).isEqualTo(PeriodMetrics.of(previous))
        assertThat(summary.changes)
            .isEqualTo(MetricsChanges.between(PeriodMetrics.of(current), PeriodMetrics.of(previous), true))
    }

    @Test
    fun givenRangesOfDifferentLength_whenOf_thenDoesNotJudgeTheErrorTotal() {
        // When
        val summary = MetricsSummary.of(period, wholeMonth, current, previous)

        // Then
        assertThat(summary.sameLength).isFalse()
        assertThat(summary.changes?.errors?.trend).isNull()
    }

    @Test
    fun givenAnEmptyComparisonPeriod_whenOf_thenHasNothingToCompareWith() {
        // When
        val summary = MetricsSummary.of(period, sameDays, current, empty)

        // Then
        assertThat(summary.current).isEqualTo(PeriodMetrics.of(current))
        assertThat(summary.previous).isNull()
        assertThat(summary.changes).isNull()
    }
}
