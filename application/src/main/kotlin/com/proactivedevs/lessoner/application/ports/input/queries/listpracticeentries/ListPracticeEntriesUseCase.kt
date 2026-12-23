package com.proactivedevs.lessoner.application.ports.input.queries.listpracticeentries

import com.proactivedevs.lessoner.application.utils.searchs.SearchResult
import com.proactivedevs.lessoner.domain.practice.PracticeEntry

interface ListPracticeEntriesUseCase {
    fun execute(query: ListPracticeEntriesQuery): SearchResult<PracticeEntry>
}
