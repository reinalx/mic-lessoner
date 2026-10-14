package com.proactivedevs.lessoner.application.ports.input.queries.listtags

import com.proactivedevs.lessoner.domain.tag.Tag

interface ListTagsUseCase {
    fun execute(query: ListTagsQuery): List<Tag>
}
