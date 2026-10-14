package com.proactivedevs.lessoner.application.ports.output.entry

import com.proactivedevs.lessoner.domain.classsession.ClassSessionId
import com.proactivedevs.lessoner.domain.entry.Entry
import com.proactivedevs.lessoner.domain.entry.EntryId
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

    fun findByClassSession(
        ownerId: OwnerId,
        classSessionId: ClassSessionId,
    ): List<Entry>

    fun findByClassSessions(
        ownerId: OwnerId,
        classSessionIds: Collection<ClassSessionId>,
    ): List<Entry>

    fun findForUpdate(
        ownerId: OwnerId,
        id: EntryId,
    ): Entry?

    fun update(entry: Entry)
}
