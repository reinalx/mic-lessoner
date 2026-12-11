package com.proactivedevs.lessoner.domain.metrics

import java.math.BigDecimal

data class PeriodComparison(
    val period: DateRange,
    val errorsPerClass: BigDecimal,
    val difference: BigDecimal,
    val trend: Trend,
)
