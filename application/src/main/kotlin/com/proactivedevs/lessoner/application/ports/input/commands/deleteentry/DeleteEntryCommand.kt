package com.proactivedevs.lessoner.application.ports.input.commands.deleteentry

import java.util.UUID

data class DeleteEntryCommand(
    val entryId: UUID,
)
