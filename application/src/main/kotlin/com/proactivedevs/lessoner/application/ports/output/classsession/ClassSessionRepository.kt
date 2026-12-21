package com.proactivedevs.lessoner.application.ports.output.classsession

import com.proactivedevs.lessoner.application.utils.searchs.SearchResult
import com.proactivedevs.lessoner.domain.classsession.ClassSession
import com.proactivedevs.lessoner.domain.classsession.ClassSessionId
import com.proactivedevs.lessoner.domain.owner.OwnerId
import java.time.Instant

interface ClassSessionRepository {
    fun lockOwner(ownerId: OwnerId)

    fun findActive(ownerId: OwnerId): ClassSession?

    fun findById(
        ownerId: OwnerId,
        id: ClassSessionId,
    ): ClassSession?

    fun findFinished(
        ownerId: OwnerId,
        page: Int,
        size: Int,
    ): SearchResult<ClassSession>

    fun countFinishedStartedBetween(
        ownerId: OwnerId,
        from: Instant,
        to: Instant,
    ): Long

    fun countFinishedEndedAfter(
        ownerId: OwnerId,
        since: Instant,
    ): Long

    fun save(session: ClassSession)
}
