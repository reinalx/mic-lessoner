package com.proactivedevs.lessoner.application.ports.input.queries.getpracticetestresult

import java.util.UUID

data class GetPracticeTestResultQuery(
    val testId: UUID,
)
