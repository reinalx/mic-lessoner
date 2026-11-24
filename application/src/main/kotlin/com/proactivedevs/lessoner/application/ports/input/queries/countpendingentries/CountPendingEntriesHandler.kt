package com.proactivedevs.lessoner.application.ports.input.queries.countpendingentries

import com.proactivedevs.lessoner.application.ports.output.entry.EntryFilters
import com.proactivedevs.lessoner.application.ports.output.entry.EntryRepository
import com.proactivedevs.lessoner.application.ports.output.owner.CurrentOwner
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional

@Service
class CountPendingEntriesHandler(
    private val entryRepository: EntryRepository,
    private val currentOwner: CurrentOwner,
) : CountPendingEntriesUseCase {
    @Transactional(readOnly = true)
    override fun execute(query: CountPendingEntriesQuery): Long =
        this.entryRepository.count(this.currentOwner.get(), EntryFilters(pending = true))
}
