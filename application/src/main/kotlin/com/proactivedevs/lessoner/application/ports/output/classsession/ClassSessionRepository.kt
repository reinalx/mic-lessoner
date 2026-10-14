package com.proactivedevs.lessoner.application.ports.output.classsession

import com.proactivedevs.lessoner.domain.classsession.ClassSession
import com.proactivedevs.lessoner.domain.classsession.ClassSessionId
import com.proactivedevs.lessoner.domain.owner.OwnerId

interface ClassSessionRepository {
    fun lockOwner(ownerId: OwnerId)

    fun findActive(ownerId: OwnerId): ClassSession?

    fun findById(
        ownerId: OwnerId,
        id: ClassSessionId,
    ): ClassSession?

    fun save(session: ClassSession)
}
