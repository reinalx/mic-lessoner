package com.proactivedevs.lessoner.application.ports.input.queries.listclasssessionentries

import java.util.UUID

data class ListClassSessionEntriesQuery(
    val classSessionId: UUID,
)
