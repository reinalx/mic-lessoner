package com.proactivedevs.lessoner.domain.entry

import java.util.UUID

data class EntryId(
    val value: UUID,
) {
    companion object {
        fun new(): EntryId = EntryId(UUID.randomUUID())
    }
}
