package com.proactivedevs.lessoner.application.ports.input.commands.updateclasssession

import java.util.UUID

data class UpdateClassSessionCommand(
    val id: UUID,
    val title: String?,
    val note: String?,
)
