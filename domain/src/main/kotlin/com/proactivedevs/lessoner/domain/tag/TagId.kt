package com.proactivedevs.lessoner.domain.tag

import java.util.UUID

data class TagId(
    val value: UUID,
) {
    companion object {
        fun new(): TagId = TagId(UUID.randomUUID())
    }
}
