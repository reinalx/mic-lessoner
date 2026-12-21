package com.proactivedevs.lessoner.domain.practice

import java.util.UUID

data class PracticeQuestionId(
    val value: UUID,
) {
    companion object {
        fun new(): PracticeQuestionId = PracticeQuestionId(UUID.randomUUID())
    }
}
