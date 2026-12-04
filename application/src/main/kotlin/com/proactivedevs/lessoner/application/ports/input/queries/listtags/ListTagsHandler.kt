package com.proactivedevs.lessoner.application.ports.input.queries.listtags

import com.proactivedevs.lessoner.application.ports.output.owner.CurrentOwner
import com.proactivedevs.lessoner.application.ports.output.tag.TagRepository
import com.proactivedevs.lessoner.domain.tag.TagRanking
import com.proactivedevs.lessoner.domain.tag.TagUsage
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional

@Service
class ListTagsHandler(
    private val tagRepository: TagRepository,
    private val currentOwner: CurrentOwner,
) : ListTagsUseCase {
    @Transactional(readOnly = true)
    override fun execute(query: ListTagsQuery): List<TagUsage> =
        TagRanking.byUsage(this.tagRepository.findUsages(this.currentOwner.get(), deleted = false))
}
