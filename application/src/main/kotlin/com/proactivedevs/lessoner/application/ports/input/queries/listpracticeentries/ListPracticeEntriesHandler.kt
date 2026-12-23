package com.proactivedevs.lessoner.application.ports.input.queries.listpracticeentries

import com.proactivedevs.lessoner.application.ports.output.owner.CurrentOwner
import com.proactivedevs.lessoner.application.ports.output.practice.PracticeRepository
import com.proactivedevs.lessoner.application.utils.searchs.SearchResult
import com.proactivedevs.lessoner.domain.practice.PracticeEntry
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional

@Service
class ListPracticeEntriesHandler(
    private val practiceRepository: PracticeRepository,
    private val currentOwner: CurrentOwner,
) : ListPracticeEntriesUseCase {
    @Transactional(readOnly = true)
    override fun execute(query: ListPracticeEntriesQuery): SearchResult<PracticeEntry> {
        val ownerId = this.currentOwner.get()
        return when (query.filter) {
            PracticeEntryFilter.STRUGGLING ->
                this.practiceRepository.findStrugglingEntries(ownerId, query.page, query.size)
            PracticeEntryFilter.MASTERED ->
                this.practiceRepository.findMasteredEntries(ownerId, query.page, query.size)
        }
    }
}
