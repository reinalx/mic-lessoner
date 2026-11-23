package com.proactivedevs.lessoner.application.ports.input.commands.restoreentry

import java.util.UUID

data class RestoreEntryCommand(
    val entryId: UUID,
)
