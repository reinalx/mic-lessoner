package com.proactivedevs.lessoner.application.ports.input.queries.listdeletedtags

import com.proactivedevs.lessoner.domain.tag.TagUsage

interface ListDeletedTagsUseCase {
    fun execute(query: ListDeletedTagsQuery): List<TagUsage>
}
