package com.proactivedevs.lessoner.domain.classsession

import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import java.time.Instant
import java.time.YearMonth
import java.time.ZoneId

class MonthRangeTest {
    @Test
    fun givenOctoberInMadrid_whenOf_thenCoversTheMonthIncludingTheClockChange() {
        // When
        val range = MonthRange.of(YearMonth.of(2026, 10), ZoneId.of("Europe/Madrid"))

        // Then
        assertThat(range.from).isEqualTo(Instant.parse("2026-09-30T22:00:00Z"))
        assertThat(range.to).isEqualTo(Instant.parse("2026-10-31T23:00:00Z"))
    }

    @Test
    fun givenDecember_whenOf_thenEndsAtTheStartOfJanuary() {
        // When
        val range = MonthRange.of(YearMonth.of(2026, 12), ZoneId.of("UTC"))

        // Then
        assertThat(range.from).isEqualTo(Instant.parse("2026-12-01T00:00:00Z"))
        assertThat(range.to).isEqualTo(Instant.parse("2027-01-01T00:00:00Z"))
    }
}
