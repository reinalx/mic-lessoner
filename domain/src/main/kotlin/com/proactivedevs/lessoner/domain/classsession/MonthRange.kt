package com.proactivedevs.lessoner.domain.classsession

import java.time.Instant
import java.time.YearMonth
import java.time.ZoneId

data class MonthRange(
    val from: Instant,
    val to: Instant,
) {
    companion object {
        fun of(
            month: YearMonth,
            zone: ZoneId,
        ): MonthRange =
            MonthRange(
                from = month.atDay(1).atStartOfDay(zone).toInstant(),
                to =
                    month
                        .plusMonths(1)
                        .atDay(1)
                        .atStartOfDay(zone)
                        .toInstant(),
            )
    }
}
