package com.proactivedevs.lessoner.application.ports.input.queries.listentries

import com.proactivedevs.lessoner.application.readmodels.entry.ListedEntry
import com.proactivedevs.lessoner.application.utils.searchs.SearchResult

interface ListEntriesUseCase {
    fun execute(query: ListEntriesQuery): SearchResult<ListedEntry>
}
