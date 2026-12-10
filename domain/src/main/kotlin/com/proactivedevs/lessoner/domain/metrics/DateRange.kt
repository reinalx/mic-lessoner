package com.proactivedevs.lessoner.domain.metrics

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.ChronoUnit

data class DateRange(
    val from: LocalDate,
    val to: LocalDate,
) {
    init {
        require(from <= to) { "A date range cannot end before it starts" }
    }

    val days: Int
        get() = ChronoUnit.DAYS.between(this.from, this.to).toInt() + 1

    operator fun contains(day: LocalDate): Boolean = day >= this.from && day <= this.to

    fun overlaps(other: DateRange): Boolean = this.from <= other.to && other.from <= this.to

    fun start(zone: ZoneId): Instant = this.from.atStartOfDay(zone).toInstant()

    fun end(zone: ZoneId): Instant =
        this.to
            .plusDays(1)
            .atStartOfDay(zone)
            .toInstant()
}
