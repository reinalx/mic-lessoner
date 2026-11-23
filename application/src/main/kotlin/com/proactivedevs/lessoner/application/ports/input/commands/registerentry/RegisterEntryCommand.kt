package com.proactivedevs.lessoner.application.ports.input.commands.registerentry

import com.proactivedevs.lessoner.domain.entry.ClassSessionRequest
import com.proactivedevs.lessoner.domain.entry.EntryType
import com.proactivedevs.lessoner.domain.idempotency.IdempotencyKey
import java.util.UUID

data class RegisterEntryCommand(
    val idempotencyKey: IdempotencyKey,
    val originalText: String,
    val correctedText: String,
    val explanation: String?,
    val tagIds: Set<UUID> = emptySet(),
    val classSession: ClassSessionRequest = ClassSessionRequest.Unspecified,
    val type: EntryType = EntryType.ERROR,
)
