package com.proactivedevs.lessoner.application.ports.input.commands.registerentry

import com.proactivedevs.lessoner.domain.idempotency.IdempotencyKey

data class RegisterEntryCommand(
    val idempotencyKey: IdempotencyKey,
    val originalText: String,
    val correctedText: String,
    val explanation: String?,
)
