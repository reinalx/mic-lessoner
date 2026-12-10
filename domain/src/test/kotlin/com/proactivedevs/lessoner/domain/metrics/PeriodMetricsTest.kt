package com.proactivedevs.lessoner.domain.metrics

import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource
import java.math.BigDecimal

class PeriodMetricsTest {
    @ParameterizedTest
    @CsvSource("4, 2, 2.0", "10, 3, 3.3", "1, 20, 0.1", "0, 4, 0.0")
    fun givenFinishedClasses_whenOf_thenAveragesTheirErrorsToOneDecimal(
        classErrors: Int,
        classes: Int,
        expected: BigDecimal,
    ) {
        // Given
        val counts = PeriodCounts(9, 0, classes, classErrors)

        // When
        val metrics = PeriodMetrics.of(counts)

        // Then
        assertThat(metrics.errorsPerClass).isEqualTo(expected)
        assertThat(metrics.errors).isEqualTo(9)
        assertThat(metrics.classes).isEqualTo(classes)
    }

    @Test
    fun givenNoFinishedClasses_whenOf_thenHasNoAverage() {
        // Given
        val counts = PeriodCounts(3, 1, 0, 0)

        // When
        val metrics = PeriodMetrics.of(counts)

        // Then
        assertThat(metrics.errorsPerClass).isNull()
    }

    @Test
    fun givenErrorsAndImprovements_whenOf_thenDividesThemToOneDecimal() {
        // Given
        val counts = PeriodCounts(14, 6, 0, 0)

        // When
        val metrics = PeriodMetrics.of(counts)

        // Then
        assertThat(metrics.errorsPerImprovement).isEqualTo(BigDecimal("2.3"))
        assertThat(metrics.improvements).isEqualTo(6)
    }

    @Test
    fun givenNoImprovements_whenOf_thenHasNoRatio() {
        // Given
        val counts = PeriodCounts(14, 0, 1, 14)

        // When
        val metrics = PeriodMetrics.of(counts)

        // Then
        assertThat(metrics.errorsPerImprovement).isNull()
    }

    @ParameterizedTest
    @CsvSource("0, 0, 0, false", "1, 0, 0, true", "0, 1, 0, true", "0, 0, 1, true")
    fun givenCounts_whenHasData_thenOnlyAnEmptyPeriodHasNone(
        errors: Int,
        improvements: Int,
        classes: Int,
        expected: Boolean,
    ) {
        // Given
        val counts = PeriodCounts(errors, improvements, classes, 0)

        // When
        val metrics = PeriodMetrics.of(counts)

        // Then
        assertThat(metrics.hasData).isEqualTo(expected)
    }
}
