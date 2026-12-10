package com.proactivedevs.lessoner.application.ports.input.queries.geterrorsbytag

import com.proactivedevs.lessoner.domain.metrics.DateRange
import java.time.ZoneId

data class GetErrorsByTagQuery(
    val period: DateRange,
    val comparisonPeriod: DateRange,
    val zone: ZoneId,
)
