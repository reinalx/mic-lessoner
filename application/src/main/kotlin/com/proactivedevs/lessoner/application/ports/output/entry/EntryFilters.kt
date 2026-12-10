package com.proactivedevs.lessoner.application.ports.output.entry

import com.proactivedevs.lessoner.domain.entry.EntryType
import com.proactivedevs.lessoner.domain.entry.OccurrencePeriod
import com.proactivedevs.lessoner.domain.entry.search.EntrySearch
import com.proactivedevs.lessoner.domain.tag.TagId

data class EntryFilters(
    val pending: Boolean? = null,
    val period: OccurrencePeriod? = null,
    val type: EntryType? = null,
    val tagIds: Set<TagId> = emptySet(),
    val untagged: Boolean = false,
    val classSession: ClassSessionFilter? = null,
    val search: EntrySearch? = null,
)
