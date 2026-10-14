package com.proactivedevs.lessoner.infrastructure.postgresql.adapters

import com.proactivedevs.lessoner.application.ports.output.tag.TagRepository
import com.proactivedevs.lessoner.domain.owner.OwnerId
import com.proactivedevs.lessoner.domain.tag.Tag
import com.proactivedevs.lessoner.domain.tag.TagId
import com.proactivedevs.lessoner.domain.tag.TagUsage
import com.proactivedevs.lessoner.infrastructure.postgresql.entities.TagDb
import com.proactivedevs.lessoner.infrastructure.postgresql.mappers.TagMapper
import com.proactivedevs.lessoner.infrastructure.postgresql.repositories.TagJpaRepository
import org.springframework.stereotype.Repository
import java.time.Instant

@Repository
class TagPostgresqlAdapter(
    private val jpaRepository: TagJpaRepository,
    private val mapper: TagMapper,
) : TagRepository {
    override fun claimInitialCatalog(
        ownerId: OwnerId,
        now: Instant,
    ): Boolean = this.jpaRepository.claimInitialCatalog(ownerId.value, now) == 1

    override fun saveAll(tags: List<Tag>) {
        this.jpaRepository.saveAll(tags.map(this.mapper::toDb))
    }

    override fun findAllByIds(
        ownerId: OwnerId,
        ids: Set<TagId>,
    ): List<Tag> =
        this.jpaRepository
            .findAllByOwnerIdAndIdIn(ownerId.value, ids.map { it.value })
            .map(this.mapper::toDomain)

    override fun findUsages(ownerId: OwnerId): List<TagUsage> =
        this.jpaRepository.findUsages(ownerId.value).map { (tag, entries) ->
            TagUsage(this.mapper.toDomain(tag as TagDb), entries as Long)
        }
}
