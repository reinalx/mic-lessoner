package com.proactivedevs.lessoner.config

import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset

class ClockConfigTest {
    private val nanosecondInstant = Instant.parse("2026-10-14T23:25:20.162340653Z")

    @Test
    fun givenNanosecondClock_whenWithDatabasePrecision_thenTruncatesToMicroseconds() {
        // Given
        val base = Clock.fixed(this.nanosecondInstant, ZoneOffset.UTC)

        // When
        val instant = ClockConfig.withDatabasePrecision(base).instant()

        // Then
        assertThat(instant).isEqualTo(Instant.parse("2026-10-14T23:25:20.162340Z"))
    }

    @Test
    fun givenApplicationClock_whenInstant_thenHasNoSubMicrosecondPart() {
        // When
        val instant = ClockConfig().clock().instant()

        // Then
        assertThat(instant.nano % 1_000).isZero()
    }
}
