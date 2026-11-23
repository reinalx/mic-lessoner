package com.proactivedevs.lessoner.application.ports.input.commands.editentry

import com.proactivedevs.lessoner.domain.entry.ClassSessionRequest
import com.proactivedevs.lessoner.domain.entry.EntryType
import java.util.UUID

data class EditEntryCommand(
    val entryId: UUID,
    val originalText: String?,
    val correctedText: String?,
    val explanation: String?,
    val tagIds: Set<UUID>? = null,
    val classSession: ClassSessionRequest = ClassSessionRequest.Unspecified,
    val type: EntryType? = null,
)
