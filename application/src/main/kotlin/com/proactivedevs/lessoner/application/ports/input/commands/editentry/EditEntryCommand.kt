package com.proactivedevs.lessoner.application.ports.input.commands.editentry

import java.util.UUID

data class EditEntryCommand(
    val entryId: UUID,
    val originalText: String?,
    val correctedText: String?,
    val explanation: String?,
    val tagIds: Set<UUID>? = null,
)
