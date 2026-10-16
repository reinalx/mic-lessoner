package com.proactivedevs.lessoner.config

import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import java.time.Clock
import java.time.Duration
import java.time.temporal.ChronoUnit

@Configuration
class ClockConfig {
    @Bean
    fun clock(): Clock = withDatabasePrecision(Clock.systemUTC())

    companion object {
        // PostgreSQL stores microseconds; a finer clock (Linux) makes responses differ from what is persisted.
        fun withDatabasePrecision(base: Clock): Clock = Clock.tick(base, Duration.of(1, ChronoUnit.MICROS))
    }
}
