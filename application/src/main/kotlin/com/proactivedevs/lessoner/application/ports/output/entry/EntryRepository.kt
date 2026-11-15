package com.proactivedevs.lessoner.application.ports.output.entry

import com.proactivedevs.lessoner.domain.entry.Entry
import com.proactivedevs.lessoner.domain.idempotency.IdempotencyKey
import com.proactivedevs.lessoner.domain.idempotency.RequestFingerprint
import com.proactivedevs.lessoner.domain.owner.OwnerId

interface EntryRepository {
    fun insertIfAbsent(
        entry: Entry,
        key: IdempotencyKey,
        fingerprint: RequestFingerprint,
    ): Boolean

    fun findByIdempotencyKey(
        ownerId: OwnerId,
        key: IdempotencyKey,
    ): IdempotentEntry?
}
