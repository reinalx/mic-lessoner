package com.proactivedevs.lessoner.domain.classsession

import java.util.UUID

data class ClassSessionId(
    val value: UUID,
) {
    companion object {
        fun new(): ClassSessionId = ClassSessionId(UUID.randomUUID())
    }
}
