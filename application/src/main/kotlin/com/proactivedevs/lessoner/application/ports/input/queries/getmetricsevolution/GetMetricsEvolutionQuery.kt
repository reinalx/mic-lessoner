package com.proactivedevs.lessoner.application.ports.input.queries.getmetricsevolution

import com.proactivedevs.lessoner.domain.metrics.DateRange
import com.proactivedevs.lessoner.domain.metrics.EvolutionGranularity
import java.time.ZoneId

data class GetMetricsEvolutionQuery(
    val selection: DateRange,
    val granularity: EvolutionGranularity,
    val zone: ZoneId,
)
