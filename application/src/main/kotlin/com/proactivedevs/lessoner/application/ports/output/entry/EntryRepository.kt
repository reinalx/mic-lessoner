package com.proactivedevs.lessoner.application.ports.output.entry

import com.proactivedevs.lessoner.application.utils.searchs.SearchResult
import com.proactivedevs.lessoner.domain.classsession.ClassSessionId
import com.proactivedevs.lessoner.domain.entry.Entry
import com.proactivedevs.lessoner.domain.entry.EntryId
import com.proactivedevs.lessoner.domain.idempotency.IdempotencyKey
import com.proactivedevs.lessoner.domain.idempotency.RequestFingerprint
import com.proactivedevs.lessoner.domain.owner.OwnerId
import java.time.Instant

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

    fun findById(
        ownerId: OwnerId,
        id: EntryId,
    ): Entry?

    fun findExistingIds(
        ownerId: OwnerId,
        ids: Collection<EntryId>,
    ): Set<EntryId>

    fun findPage(
        ownerId: OwnerId,
        filters: EntryFilters,
        page: Int,
        size: Int,
    ): SearchResult<Entry>

    fun count(
        ownerId: OwnerId,
        filters: EntryFilters,
    ): Long

    fun findForUpdate(
        ownerId: OwnerId,
        id: EntryId,
    ): Entry?

    fun update(entry: Entry)

    fun markDeleted(
        ownerId: OwnerId,
        id: EntryId,
        now: Instant,
    ): Boolean

    fun purgeDeletedExcept(
        ownerId: OwnerId,
        id: EntryId,
    )

    fun restore(
        ownerId: OwnerId,
        id: EntryId,
    ): Boolean
}
