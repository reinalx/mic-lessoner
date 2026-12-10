package com.proactivedevs.lessoner.application.ports.input.queries.getmetricssummary

import com.proactivedevs.lessoner.domain.metrics.DateRange
import java.time.ZoneId

data class GetMetricsSummaryQuery(
    val period: DateRange,
    val comparisonPeriod: DateRange,
    val zone: ZoneId,
)
