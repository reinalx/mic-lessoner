package com.proactivedevs.lessoner.application.readmodels.entry

import com.proactivedevs.lessoner.domain.entry.Entry
import com.proactivedevs.lessoner.domain.tag.Tag

data class TaggedEntry(
    val entry: Entry,
    val tags: List<Tag>,
)
