package com.proactivedevs.lessoner.application.ports.input.queries.listentries

import com.proactivedevs.lessoner.application.ports.output.entry.EntryRepository
import com.proactivedevs.lessoner.application.ports.output.owner.CurrentOwner
import com.proactivedevs.lessoner.application.readmodels.entry.EntryHighlight
import com.proactivedevs.lessoner.application.readmodels.entry.ListedEntry
import com.proactivedevs.lessoner.application.readmodels.entry.TaggedEntries
import com.proactivedevs.lessoner.application.utils.searchs.SearchResult
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional

@Service
class ListEntriesHandler(
    private val entryRepository: EntryRepository,
    private val taggedEntries: TaggedEntries,
    private val currentOwner: CurrentOwner,
) : ListEntriesUseCase {
    @Transactional(readOnly = true)
    override fun execute(query: ListEntriesQuery): SearchResult<ListedEntry> {
        val ownerId = this.currentOwner.get()
        val found = this.entryRepository.findPage(ownerId, query.filters, query.page, query.size)
        return SearchResult(
            items =
                this.taggedEntries.of(ownerId, found.items).map { tagged ->
                    ListedEntry(tagged, query.filters.search?.let { EntryHighlight.of(tagged, it) })
                },
            totalElements = found.totalElements,
            totalPages = found.totalPages,
            page = found.page,
            size = found.size,
        )
    }
}
