package com.proactivedevs.lessoner.infrastructure.postgresql.repositories

import com.proactivedevs.lessoner.infrastructure.postgresql.entities.ReviewItemDb
import org.springframework.data.jpa.repository.JpaRepository
import java.util.UUID

interface ReviewItemJpaRepository : JpaRepository<ReviewItemDb, UUID> {
    fun findByEntryIdAndOwnerId(
        entryId: UUID,
        ownerId: UUID,
    ): ReviewItemDb?

    fun deleteByEntryIdAndOwnerId(
        entryId: UUID,
        ownerId: UUID,
    )
}
