package com.proactivedevs.lessoner.application.ports.input.commands.startpracticetest

import java.time.ZoneId

data class StartPracticeTestCommand(
    val zone: ZoneId,
)
