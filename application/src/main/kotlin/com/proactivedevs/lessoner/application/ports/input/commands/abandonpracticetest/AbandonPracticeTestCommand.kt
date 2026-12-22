package com.proactivedevs.lessoner.application.ports.input.commands.abandonpracticetest

import java.util.UUID

data class AbandonPracticeTestCommand(
    val testId: UUID,
)
