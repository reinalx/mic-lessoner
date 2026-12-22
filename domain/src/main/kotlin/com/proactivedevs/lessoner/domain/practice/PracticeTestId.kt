package com.proactivedevs.lessoner.domain.practice

import java.util.UUID

data class PracticeTestId(
    val value: UUID,
) {
    companion object {
        fun new(): PracticeTestId = PracticeTestId(UUID.randomUUID())
    }
}
