package com.proactivedevs.lessoner.application.ports.input.commands.startclasssession

data class StartClassSessionCommand(
    val title: String?,
    val note: String?,
    val finishActive: Boolean,
)
