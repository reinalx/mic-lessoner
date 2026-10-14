package com.proactivedevs.lessoner.infrastructure.postgresql.repositories

import com.proactivedevs.lessoner.infrastructure.postgresql.entities.ClassSessionDb
import org.springframework.data.jpa.repository.JpaRepository
import java.util.UUID

interface ClassSessionJpaRepository : JpaRepository<ClassSessionDb, UUID> {
    fun findByOwnerIdAndEndedAtIsNull(ownerId: UUID): ClassSessionDb?

    fun findByIdAndOwnerId(
        id: UUID,
        ownerId: UUID,
    ): ClassSessionDb?
}
