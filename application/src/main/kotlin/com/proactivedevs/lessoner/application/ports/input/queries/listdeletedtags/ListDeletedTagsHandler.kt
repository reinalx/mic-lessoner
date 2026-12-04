package com.proactivedevs.lessoner.application.ports.input.queries.listdeletedtags

import com.proactivedevs.lessoner.application.ports.output.owner.CurrentOwner
import com.proactivedevs.lessoner.application.ports.output.tag.TagRepository
import com.proactivedevs.lessoner.domain.tag.Tag
import com.proactivedevs.lessoner.domain.tag.TagUsage
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional

@Service
class ListDeletedTagsHandler(
    private val tagRepository: TagRepository,
    private val currentOwner: CurrentOwner,
) : ListDeletedTagsUseCase {
    @Transactional(readOnly = true)
    override fun execute(query: ListDeletedTagsQuery): List<TagUsage> =
        this.tagRepository
            .findUsages(this.currentOwner.get(), deleted = true)
            .sortedWith(compareBy(Tag.BY_NAME) { it.tag })
}
