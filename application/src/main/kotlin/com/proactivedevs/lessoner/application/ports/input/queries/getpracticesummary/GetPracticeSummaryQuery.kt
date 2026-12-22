package com.proactivedevs.lessoner.application.ports.input.queries.getpracticesummary

import java.time.ZoneId

data class GetPracticeSummaryQuery(
    val zone: ZoneId,
)
