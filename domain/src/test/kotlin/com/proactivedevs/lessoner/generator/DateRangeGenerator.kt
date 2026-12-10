package com.proactivedevs.lessoner.generator

import com.proactivedevs.lessoner.domain.metrics.DateRange
import org.instancio.Random
import java.time.LocalDate

class DateRangeGenerator : DomainGenerator<DateRange> {
    override fun targetClass(): Class<DateRange> = DateRange::class.java

    override fun generate(random: Random): DateRange {
        val from = LocalDate.of(2026, 1, 1).plusDays(random.intRange(0, 365).toLong())
        return DateRange(from, from.plusDays(random.intRange(0, 90).toLong()))
    }
}
