package com.proactivedevs.lessoner.domain.metrics

import com.proactivedevs.lessoner.domain.tag.TagId

data class TagErrorCounts(
    val byTag: Map<TagId, Int>,
    val untagged: Int,
)
