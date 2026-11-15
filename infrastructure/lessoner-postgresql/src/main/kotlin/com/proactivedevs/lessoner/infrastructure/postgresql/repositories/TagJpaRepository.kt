package com.proactivedevs.lessoner.infrastructure.postgresql.repositories

import com.proactivedevs.lessoner.infrastructure.postgresql.entities.TagDb
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Modifying
import org.springframework.data.jpa.repository.Query
import org.springframework.data.repository.query.Param
import java.time.Instant
import java.util.UUID

interface TagJpaRepository : JpaRepository<TagDb, UUID> {
    @Modifying
    @Query(
        value =
            "INSERT INTO lessoner.tag_catalog_seed (owner_id, seeded_at) " +
                "VALUES (:ownerId, :seededAt) ON CONFLICT (owner_id) DO NOTHING",
        nativeQuery = true,
    )
    fun claimInitialCatalog(
        @Param("ownerId") ownerId: UUID,
        @Param("seededAt") seededAt: Instant,
    ): Int

    fun findAllByOwnerIdAndIdIn(
        ownerId: UUID,
        ids: Collection<UUID>,
    ): List<TagDb>

    @Query(
        "select t, (select count(e) from EntryDb e join e.tagIds ti where ti = t.id and e.ownerId = :ownerId) " +
            "from TagDb t where t.ownerId = :ownerId",
    )
    fun findUsages(
        @Param("ownerId") ownerId: UUID,
    ): List<Array<Any>>
}
