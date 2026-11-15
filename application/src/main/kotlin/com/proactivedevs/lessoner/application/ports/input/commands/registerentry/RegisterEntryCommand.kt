package com.proactivedevs.lessoner.application.ports.input.commands.registerentry

import com.proactivedevs.lessoner.domain.idempotency.IdempotencyKey
import java.util.UUID

data class RegisterEntryCommand(
    val idempotencyKey: IdempotencyKey,
    val originalText: String,
    val correctedText: String,
    val explanation: String?,
    val tagIds: Set<UUID> = emptySet(),
)
