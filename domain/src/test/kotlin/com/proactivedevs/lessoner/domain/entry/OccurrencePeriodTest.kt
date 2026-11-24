package com.proactivedevs.lessoner.domain.entry

import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatThrownBy
import org.junit.jupiter.api.Test
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

class OccurrencePeriodTest {
    private val madrid = ZoneId.of("Europe/Madrid")

    @Test
    fun givenTheSameDay_whenOf_thenCoversTheWholeDay() {
        // When
        val period = OccurrencePeriod.of(LocalDate.of(2026, 10, 13), LocalDate.of(2026, 10, 13), this.madrid)

        // Then
        assertThat(period.start).isEqualTo(Instant.parse("2026-10-12T22:00:00Z"))
        assertThat(period.end).isEqualTo(Instant.parse("2026-10-13T22:00:00Z"))
    }

    @Test
    fun givenOnlyFrom_whenOf_thenHasNoEnd() {
        // When
        val period = OccurrencePeriod.of(LocalDate.of(2026, 10, 1), null, this.madrid)

        // Then
        assertThat(period.start).isEqualTo(Instant.parse("2026-09-30T22:00:00Z"))
        assertThat(period.end).isNull()
    }

    @Test
    fun givenOnlyTo_whenOf_thenHasNoStart() {
        // When
        val period = OccurrencePeriod.of(null, LocalDate.of(2026, 10, 31), this.madrid)

        // Then
        assertThat(period.start).isNull()
        assertThat(period.end).isEqualTo(Instant.parse("2026-10-31T23:00:00Z"))
    }

    @Test
    fun givenTheDayOfTheClockChange_whenOf_thenLasts25Hours() {
        // When
        val period = OccurrencePeriod.of(LocalDate.of(2026, 10, 25), LocalDate.of(2026, 10, 25), this.madrid)

        // Then
        assertThat(Duration.between(period.start, period.end)).isEqualTo(Duration.ofHours(25))
    }

    @Test
    fun givenNoDates_whenOf_thenFails() {
        assertThatThrownBy { OccurrencePeriod.of(null, null, this.madrid) }
            .isInstanceOf(IllegalArgumentException::class.java)
    }

    @Test
    fun givenToBeforeFrom_whenOf_thenFails() {
        assertThatThrownBy { OccurrencePeriod.of(LocalDate.of(2026, 10, 31), LocalDate.of(2026, 10, 1), this.madrid) }
            .isInstanceOf(IllegalArgumentException::class.java)
    }
}
