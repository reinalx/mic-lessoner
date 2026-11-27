package com.proactivedevs.lessoner.domain.entry

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

data class OccurrencePeriod(
    val start: Instant?,
    val end: Instant?,
) {
    init {
        require(start != null || end != null) { "An occurrence period needs a start or an end" }
        require(start == null || end == null || start < end) { "An occurrence period cannot end before it starts" }
    }

    companion object {
        fun of(
            from: LocalDate?,
            to: LocalDate?,
            zone: ZoneId,
        ): OccurrencePeriod =
            OccurrencePeriod(
                start = from?.atStartOfDay(zone)?.toInstant(),
                end = to?.plusDays(1)?.atStartOfDay(zone)?.toInstant(),
            )
    }
}
