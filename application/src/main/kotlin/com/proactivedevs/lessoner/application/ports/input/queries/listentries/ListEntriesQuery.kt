package com.proactivedevs.lessoner.application.ports.input.queries.listentries

import com.proactivedevs.lessoner.application.ports.output.entry.EntryFilters
import com.proactivedevs.lessoner.application.utils.searchs.SearchQuery

data class ListEntriesQuery(
    override val filters: EntryFilters,
    override val page: Int,
    override val size: Int,
) : SearchQuery<EntryFilters>
