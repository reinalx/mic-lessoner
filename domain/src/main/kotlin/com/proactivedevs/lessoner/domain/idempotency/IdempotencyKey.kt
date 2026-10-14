package com.proactivedevs.lessoner.domain.idempotency

import java.util.UUID

data class IdempotencyKey(
    val value: UUID,
)
