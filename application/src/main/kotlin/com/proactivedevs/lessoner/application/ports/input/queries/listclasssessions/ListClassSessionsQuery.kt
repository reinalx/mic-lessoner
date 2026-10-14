package com.proactivedevs.lessoner.application.ports.input.queries.listclasssessions

import java.time.ZoneId

data class ListClassSessionsQuery(
    val page: Int,
    val size: Int,
    val zone: ZoneId,
)
