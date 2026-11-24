package com.proactivedevs.lessoner.application.ports.input.queries.getentry

import java.util.UUID

data class GetEntryQuery(
    val entryId: UUID,
)
