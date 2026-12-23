package com.proactivedevs.lessoner.application.ports.input.queries.listpracticetests

import java.time.ZoneId

data class ListPracticeTestsQuery(
    val page: Int,
    val size: Int,
    val zone: ZoneId,
)
