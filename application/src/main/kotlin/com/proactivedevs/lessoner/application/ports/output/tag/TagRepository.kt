package com.proactivedevs.lessoner.application.ports.output.tag

import com.proactivedevs.lessoner.domain.owner.OwnerId
import com.proactivedevs.lessoner.domain.tag.Tag
import com.proactivedevs.lessoner.domain.tag.TagId
import com.proactivedevs.lessoner.domain.tag.TagUsage
import java.time.Instant

interface TagRepository {
    fun claimInitialCatalog(
        ownerId: OwnerId,
        now: Instant,
    ): Boolean

    fun saveAll(tags: List<Tag>)

    fun findAllByIds(
        ownerId: OwnerId,
        ids: Set<TagId>,
    ): List<Tag>

    fun findUsages(ownerId: OwnerId): List<TagUsage>
}
