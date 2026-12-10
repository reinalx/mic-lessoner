package com.proactivedevs.lessoner.domain.metrics

import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatThrownBy
import org.instancio.Instancio
import org.junit.jupiter.api.Test
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

class DateRangeTest {
    private val madrid = ZoneId.of("Europe/Madrid")

    @Test
    fun givenSeveralDays_whenDays_thenCountsBothEnds() {
        // Given
        val range = DateRange(LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 10))

        // When
        val days = range.days

        // Then
        assertThat(days).isEqualTo(10)
    }

    @Test
    fun givenASingleDay_whenDays_thenIsOne() {
        // Given
        val day = LocalDate.of(2026, 12, 1)

        // When
        val range = DateRange(day, day)

        // Then
        assertThat(range.days).isEqualTo(1)
    }

    @Test
    fun givenAnEndBeforeTheStart_whenCreate_thenThrows() {
        // Given
        val from = LocalDate.of(2026, 12, 10)

        // When
        val creation = { DateRange(from, from.minusDays(1)) }

        // Then
        assertThatThrownBy { creation() }.isInstanceOf(IllegalArgumentException::class.java)
    }

    @Test
    fun givenARange_whenStartAndEnd_thenGoFromMidnightToTheMidnightAfterTheLastDay() {
        // Given
        val range = DateRange(LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 10))

        // When
        val start = range.start(madrid)
        val end = range.end(madrid)

        // Then
        assertThat(start).isEqualTo(Instant.parse("2026-11-30T23:00:00Z"))
        assertThat(end).isEqualTo(Instant.parse("2026-12-10T23:00:00Z"))
    }

    @Test
    fun givenTheDayTheClocksGoBack_whenStartAndEnd_thenCoversTwentyFiveHours() {
        // Given
        val day = LocalDate.of(2026, 10, 25)

        // When
        val range = DateRange(day, day)

        // Then
        assertThat(range.start(madrid)).isEqualTo(Instant.parse("2026-10-24T22:00:00Z"))
        assertThat(range.end(madrid)).isEqualTo(Instant.parse("2026-10-25T23:00:00Z"))
    }

    @Test
    fun givenAnyGeneratedRange_whenDays_thenIsAtLeastOne() {
        // Given
        val range = Instancio.create(DateRange::class.java)

        // When
        val days = range.days

        // Then
        assertThat(days).isPositive()
    }
}
